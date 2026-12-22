package botsarena.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** A client under full control of a test: sends any text and shows what the server answers. */
final class RawClient implements WebSocket.Listener {

    static final String KEY = "test-key";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private final CompletableFuture<Integer> closeCode = new CompletableFuture<>();
    private final StringBuilder partial = new StringBuilder();
    private final WebSocket socket;

    RawClient(int port) {
        this(port, "/bot");
    }

    RawClient(int port, String path) {
        socket = HTTP.newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + path), this).join();
    }

    static RawClient joined(int port, String name) throws Exception {
        RawClient client = new RawClient(port);
        client.hello(name, KEY);
        client.expect("welcome");
        return client;
    }

    void hello(String name, String key) {
        send("{\"type\":\"hello\",\"name\":\"" + name + "\",\"key\":\"" + key + "\"}");
    }

    void send(String text) {
        socket.sendText(text, true).join();
    }

    void disconnect() {
        socket.abort();
    }

    JsonNode expect(String type) throws Exception {
        String text = received.poll(5, TimeUnit.SECONDS);
        if (text == null) {
            throw new AssertionError("No message, expected: " + type);
        }
        JsonNode message = JSON.readTree(text);
        if (!message.path("type").asText().equals(type)) {
            throw new AssertionError("Expected " + type + " but got " + text);
        }
        return message;
    }

    int closeCode() throws Exception {
        return closeCode.get(5, TimeUnit.SECONDS);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        partial.append(data);
        if (last) {
            received.add(partial.toString());
            partial.setLength(0);
        }
        webSocket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int code, String reason) {
        closeCode.complete(code);
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        closeCode.completeExceptionally(error);
    }
}
