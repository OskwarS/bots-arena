package botsarena.server;

import botsarena.match.BotSession;
import java.time.Duration;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.WriteCallback;

/** A bot connected over WebSocket. */
final class ConnectedBot implements Contestant {

    private final Session socket;
    private final BotSession session;
    private final WriteCallback onWriteFailure;
    private volatile boolean awaitingPong;

    ConnectedBot(String name, Session socket, Duration turnLimit) {
        this.socket = socket;
        this.session = new BotSession(name, request -> send(BotProtocol.turn(request, turnLimit)));
        this.onWriteFailure = new WriteCallback() {
            @Override
            public void writeFailed(Throwable cause) {
                session.onDisconnect();
            }
        };
    }

    @Override
    public String name() {
        return session.name();
    }

    @Override
    public boolean isConnected() {
        return session.isConnected();
    }

    BotSession session() {
        return session;
    }

    /**
     * Returns immediately. Javalin's own send() waits until the data is written, so a bot that
     * stopped reading could freeze a match despite the turn limit.
     */
    void send(String text) {
        socket.getRemote().sendString(text, onWriteFailure);
    }

    /**
     * Disconnects the bot if the previous ping is still unanswered. Jetty's idle timeout does not
     * detect a frozen bot, because it did not expire while the server kept sending pings.
     */
    void ping() {
        if (awaitingPong) {
            socket.disconnect();
            return;
        }
        awaitingPong = true;
        send(BotProtocol.ping());
    }

    void onPong() {
        awaitingPong = false;
    }
}
