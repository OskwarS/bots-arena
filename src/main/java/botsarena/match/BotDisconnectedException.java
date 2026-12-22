package botsarena.match;

public class BotDisconnectedException extends RuntimeException {

    public BotDisconnectedException(String botName) {
        super("Bot disconnected: " + botName);
    }
}
