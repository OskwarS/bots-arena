package botsarena.match;

public class InvalidMoveException extends RuntimeException {

    public InvalidMoveException(String botName) {
        super("Bot sent an invalid message: " + botName);
    }
}
