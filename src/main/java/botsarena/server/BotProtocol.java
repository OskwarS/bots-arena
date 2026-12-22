package botsarena.server;

import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.match.MatchResult;
import botsarena.match.TurnRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.regex.Pattern;

/** Translates between JSON and Java; described in docs/protokol.md. */
final class BotProtocol {

    sealed interface BotMessage {
    }

    record Hello(String name, String key) implements BotMessage {
    }

    record MoveMessage(String matchId, int turn, Move move) implements BotMessage {
    }

    record Pong() implements BotMessage {
    }

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,20}");
    private static final ObjectMapper JSON = new ObjectMapper();

    private BotProtocol() {
    }

    /** Bots are not trusted, so every field is checked before use. */
    static BotMessage parse(String text) throws ProtocolException {
        JsonNode message;
        try {
            message = JSON.readTree(text);
        } catch (JsonProcessingException e) {
            throw new ProtocolException("Message is not valid JSON");
        }
        return switch (message.path("type").asText()) {
            case "hello" -> parseHello(message);
            case "move" -> parseMove(message);
            case "pong" -> new Pong();
            default -> throw new ProtocolException("Unknown message type");
        };
    }

    private static Hello parseHello(JsonNode message) throws ProtocolException {
        String name = requiredText(message, "name");
        if (!NAME.matcher(name).matches()) {
            throw new ProtocolException("Name must be 1-20 letters, digits, '_' or '-'");
        }
        return new Hello(name, requiredText(message, "key"));
    }

    private static MoveMessage parseMove(JsonNode message) throws ProtocolException {
        JsonNode turn = message.path("turn");
        if (!turn.isInt()) {
            throw new ProtocolException("Field 'turn' must be an integer");
        }
        Move move;
        try {
            move = Move.valueOf(requiredText(message, "move"));
        } catch (IllegalArgumentException e) {
            throw new ProtocolException("Unknown move");
        }
        return new MoveMessage(requiredText(message, "matchId"), turn.intValue(), move);
    }

    private static String requiredText(JsonNode message, String field) throws ProtocolException {
        JsonNode value = message.path(field);
        if (!value.isTextual()) {
            throw new ProtocolException("Field '" + field + "' must be text");
        }
        return value.textValue();
    }

    static String welcome(String name) {
        return JSON.createObjectNode().put("type", "welcome").put("name", name).toString();
    }

    static String ping() {
        return JSON.createObjectNode().put("type", "ping").toString();
    }

    static String error(String message) {
        return JSON.createObjectNode().put("type", "error").put("message", message).toString();
    }

    static String turn(TurnRequest request, Duration limit) {
        return JSON.createObjectNode()
                .put("type", "turn")
                .put("matchId", request.matchId())
                .put("turn", request.turn())
                .put("timeLimitMs", limit.toMillis())
                .put("you", request.you().name())
                .putPOJO("positionA", request.state().positionA())
                .putPOJO("positionB", request.state().positionB())
                .putPOJO("rows", request.state().rows())
                .toString();
    }

    static String end(String matchId, Player you, MatchResult result) {
        String outcome = "DRAW";
        if (result.winner() != null) {
            outcome = result.winner() == you ? "WIN" : "LOSS";
        }
        return JSON.createObjectNode()
                .put("type", "end")
                .put("matchId", matchId)
                .put("result", outcome)
                .put("reason", result.reason().name())
                .toString();
    }
}
