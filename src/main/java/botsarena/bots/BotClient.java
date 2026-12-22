package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Connects a strategy to the arena. Talks to the server only through the public protocol. */
public final class BotClient implements WebSocket.Listener {

    private static final Logger LOG = LoggerFactory.getLogger(BotClient.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final URI uri;
    private final String name;
    private final String key;
    private final Strategy strategy;
    private final StringBuilder partial = new StringBuilder();
    private final CompletableFuture<Void> closed = new CompletableFuture<>();
    /** WebSocket allows one send at a time, so each one is chained after the previous. */
    private CompletableFuture<WebSocket> lastSend;

    public BotClient(URI uri, String name, String key, Strategy strategy) {
        this.uri = uri;
        this.name = name;
        this.key = key;
        this.strategy = strategy;
    }

    /** Plays until the connection is closed. */
    public void run() {
        try (HttpClient http = HttpClient.newHttpClient()) {
            http.newWebSocketBuilder().buildAsync(uri, this).join();
            closed.join();
        }
    }

    @Override
    public void onOpen(WebSocket socket) {
        lastSend = CompletableFuture.completedFuture(socket);
        send(JSON.createObjectNode().put("type", "hello").put("name", name).put("key", key));
        socket.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
        partial.append(data);
        if (last) {
            String text = partial.toString();
            partial.setLength(0);
            onMessage(text);
        }
        socket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket socket, int code, String reason) {
        LOG.info("{}: connection closed ({}) {}", name, code, reason);
        closed.complete(null);
        return null;
    }

    @Override
    public void onError(WebSocket socket, Throwable error) {
        LOG.warn("{}: connection lost: {}", name, error.toString());
        closed.complete(null);
    }

    private void onMessage(String text) {
        JsonNode message;
        try {
            message = JSON.readTree(text);
        } catch (JsonProcessingException e) {
            LOG.warn("{}: unreadable message from the server", name);
            return;
        }
        switch (message.path("type").asText()) {
            case "turn" -> answer(message);
            case "ping" -> send(JSON.createObjectNode().put("type", "pong"));
            case "end" -> LOG.info("{}: {} ({})", name,
                    message.path("result").asText(), message.path("reason").asText());
            case "error" -> LOG.warn("{}: {}", name, message.path("message").asText());
            default -> { }
        }
    }

    private void answer(JsonNode turn) {
        Move move = strategy.choose(Player.valueOf(turn.path("you").asText()), readState(turn));
        send(JSON.createObjectNode()
                .put("type", "move")
                .put("matchId", turn.path("matchId").asText())
                .put("turn", turn.path("turn").asInt())
                .put("move", move.name()));
    }

    private static GameState readState(JsonNode turn) {
        List<String> rows = new ArrayList<>();
        turn.path("rows").forEach(row -> rows.add(row.asText()));
        return new GameState(turn.path("turn").asInt(),
                readPosition(turn.path("positionA")), readPosition(turn.path("positionB")), rows);
    }

    private static Position readPosition(JsonNode node) {
        return new Position(node.path("x").asInt(), node.path("y").asInt());
    }

    private void send(JsonNode message) {
        lastSend = lastSend.thenCompose(socket -> socket.sendText(message.toString(), true));
    }
}
