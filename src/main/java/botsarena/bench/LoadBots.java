package botsarena.bench;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Semaphore;

/** Many tiny bots in one process; they answer at once, so any delay is on the way or in the server. */
final class LoadBots {

    private static final int CLIENTS = 8;
    /** More at once would overflow the queue of connections waiting to be accepted. */
    private static final int PARALLEL_CONNECTS = 16;
    private static final long TURN_PAUSE_NANOS = 100_000_000;
    private static final ConcurrentLinkedQueue<long[]> LATENCIES = new ConcurrentLinkedQueue<>();

    private LoadBots() {
    }

    public static void main(String[] args) throws Exception {
        URI uri = URI.create("ws://localhost:" + args[0] + "/bot");
        int count = Integer.parseInt(args[1]);
        int seconds = Integer.parseInt(args[2]);
        List<HttpClient> clients = new ArrayList<>();
        for (int i = 0; i < CLIENTS; i++) {
            clients.add(HttpClient.newHttpClient());
        }
        Semaphore connecting = new Semaphore(PARALLEL_CONNECTS);
        for (int i = 0; i < count; i++) {
            connecting.acquire();
            clients.get(i % CLIENTS).newWebSocketBuilder().buildAsync(uri, new Bot("bot" + i))
                    .whenComplete((socket, error) -> {
                        connecting.release();
                        if (error != null) {
                            System.out.println("Could not connect: " + error);
                        }
                    });
        }
        connecting.acquire(PARALLEL_CONNECTS);
        System.out.println("BOTS connected: " + count);
        Thread.sleep(seconds * 1000L);
        printLatencies();
        System.exit(0);
    }

    /** The time between two turns minus the pause: both bots asked, answered, and the turn played. */
    private static void printLatencies() {
        long[] sorted = LATENCIES.stream().flatMapToLong(java.util.Arrays::stream)
                .filter(value -> value != 0).sorted().toArray();
        System.out.printf("BOTS turn time without the pause: median %.1f ms, p99 %.1f ms,"
                        + " p99.9 %.1f ms, max %.1f ms%n",
                at(sorted, 0.5), at(sorted, 0.99), at(sorted, 0.999), at(sorted, 1));
    }

    private static double at(long[] sorted, double quantile) {
        int index = (int) Math.min(sorted.length - 1, sorted.length * quantile);
        return (sorted[index] - TURN_PAUSE_NANOS) / 1e6;
    }

    private static final class Bot implements WebSocket.Listener {
        private final String name;
        private final StringBuilder text = new StringBuilder();
        private CompletableFuture<WebSocket> lastSend;
        private String matchId = "";
        private long lastTurnAt;
        private long[] buffer = new long[256];
        private int used;

        Bot(String name) {
            this.name = name;
        }

        @Override
        public void onOpen(WebSocket socket) {
            lastSend = CompletableFuture.completedFuture(socket);
            send("{\"type\":\"hello\",\"name\":\"" + name + "\",\"key\":\"" + LoadTest.KEY + "\"}");
            socket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            text.append(data);
            if (last) {
                onMessage(text.toString());
                text.setLength(0);
            }
            socket.request(1);
            return null;
        }

        private void onMessage(String message) {
            if (message.startsWith("{\"type\":\"turn\"")) {
                long now = System.nanoTime();
                String id = between(message, "\"matchId\":\"", '"');
                String turn = between(message, "\"turn\":", ',');
                String move = turn.charAt(turn.length() - 1) % 2 == 0 ? "UP" : "DOWN";
                send("{\"type\":\"move\",\"matchId\":\"" + id + "\",\"turn\":" + turn
                        + ",\"move\":\"" + move + "\"}");
                if (id.equals(matchId)) {
                    record(now - lastTurnAt);
                }
                matchId = id;
                lastTurnAt = now;
            } else if (message.startsWith("{\"type\":\"ping\"")) {
                send("{\"type\":\"pong\"}");
            }
        }

        private void record(long nanos) {
            if (used == 0) {
                buffer = new long[256];
                LATENCIES.add(buffer);
            }
            buffer[used] = nanos;
            used = (used + 1) % buffer.length;
        }

        private static String between(String text, String prefix, char end) {
            int start = text.indexOf(prefix) + prefix.length();
            return text.substring(start, text.indexOf(end, start));
        }

        private void send(String message) {
            lastSend = lastSend.thenCompose(socket -> socket.sendText(message, true));
        }
    }
}
