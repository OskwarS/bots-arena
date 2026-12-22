package botsarena.server;

import botsarena.game.GameState;
import botsarena.game.Player;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.function.Consumer;

/**
 * Shows running matches to viewers without ever slowing the matches down.
 *
 * <p>Match threads only store their latest state. A separate timer calls {@link #publish}, which
 * builds one frame for everybody. Every viewer has a short queue and a thread of its own, so
 * a slow browser fills only its own queue. Each frame is a complete picture, so when the queue is
 * full the oldest frame can be dropped safely.
 */
final class LiveFeed {

    private static final int MAX_SHOWN_MATCHES = 4;
    private static final int QUEUED_FRAMES = 10;
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final class Viewer {
        private final BlockingQueue<String> frames = new ArrayBlockingQueue<>(QUEUED_FRAMES);
        private final Thread writer;

        Viewer(Consumer<String> sender) {
            writer = Thread.startVirtualThread(() -> {
                try {
                    while (true) {
                        sender.accept(frames.take());
                    }
                } catch (InterruptedException e) {
                    // The viewer left.
                }
            });
        }

        void show(String frame) {
            while (!frames.offer(frame)) {
                frames.poll();
            }
        }
    }

    private final int maxViewers;
    private final Map<String, LiveMatch> matches = new LinkedHashMap<>();
    private final Map<String, Viewer> viewers = new HashMap<>();
    private String lastFrame = "";

    LiveFeed(int maxViewers) {
        this.maxViewers = maxViewers;
    }

    void update(LiveMatch match) {
        synchronized (matches) {
            matches.put(match.id(), match);
        }
    }

    void remove(String matchId) {
        synchronized (matches) {
            matches.remove(matchId);
        }
    }

    /**
     * Returns false when there are too many viewers already.
     *
     * @param sender may block; it is called on the viewer's own thread
     */
    boolean addViewer(String id, Consumer<String> sender) {
        synchronized (viewers) {
            if (viewers.size() >= maxViewers) {
                return false;
            }
            Viewer viewer = new Viewer(sender);
            viewers.put(id, viewer);
            viewer.show(frame());
            return true;
        }
    }

    void removeViewer(String id) {
        synchronized (viewers) {
            Viewer viewer = viewers.remove(id);
            if (viewer != null) {
                viewer.writer.interrupt();
            }
        }
    }

    /** Sends the current state to all viewers, unless nothing has changed. */
    void publish() {
        synchronized (viewers) {
            if (viewers.isEmpty()) {
                return;
            }
            String frame = frame();
            if (!frame.equals(lastFrame)) {
                lastFrame = frame;
                viewers.values().forEach(viewer -> viewer.show(frame));
            }
        }
    }

    private String frame() {
        List<LiveMatch> shown;
        synchronized (matches) {
            shown = matches.values().stream().limit(MAX_SHOWN_MATCHES).toList();
        }
        ObjectNode frame = JSON.createObjectNode().put("type", "live");
        ArrayNode list = frame.putArray("matches");
        shown.forEach(match -> list.add(toJson(match)));
        return frame.toString();
    }

    private static ObjectNode toJson(LiveMatch match) {
        GameState state = match.state();
        ObjectNode json = JSON.createObjectNode()
                .put("id", match.id())
                .put("botA", match.botA())
                .put("botB", match.botB())
                .put("turn", state.turn())
                .putPOJO("positionA", state.positionA())
                .putPOJO("positionB", state.positionB())
                .putPOJO("rows", state.rows())
                .put("scoreA", state.score(Player.A))
                .put("scoreB", state.score(Player.B))
                .put("missedA", match.missedA())
                .put("missedB", match.missedB());
        if (match.result() != null) {
            Player winner = match.result().winner();
            json.put("winner", winner == null ? null : winner.name());
            json.put("reason", match.result().reason().name());
        }
        return json;
    }
}
