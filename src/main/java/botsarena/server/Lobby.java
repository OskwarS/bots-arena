package botsarena.server;

import java.util.function.BiConsumer;

/** Pairs bots in the order they arrive. */
final class Lobby {

    private final BiConsumer<ConnectedBot, ConnectedBot> onPair;
    private ConnectedBot waiting;

    /** @param onPair starts a match; must return quickly */
    Lobby(BiConsumer<ConnectedBot, ConnectedBot> onPair) {
        this.onPair = onPair;
    }

    synchronized void enter(ConnectedBot bot) {
        if (waiting == null) {
            waiting = bot;
            return;
        }
        ConnectedBot opponent = waiting;
        waiting = null;
        onPair.accept(opponent, bot);
    }

    synchronized void leave(ConnectedBot bot) {
        if (waiting == bot) {
            waiting = null;
        }
    }
}
