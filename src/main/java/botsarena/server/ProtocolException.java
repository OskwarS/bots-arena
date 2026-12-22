package botsarena.server;

/** The bot sent something that is not a valid message. */
public class ProtocolException extends Exception {

    public ProtocolException(String message) {
        super(message);
    }
}
