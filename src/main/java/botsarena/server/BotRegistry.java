package botsarena.server;

import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Connected bots by name; makes sure a name is used by one connection at a time. */
final class BotRegistry {

    private final ConcurrentMap<String, ConnectedBot> bots = new ConcurrentHashMap<>();

    /** Returns false when the name is taken. Checking and adding is a single atomic operation. */
    boolean add(ConnectedBot bot) {
        return bots.putIfAbsent(bot.name(), bot) == null;
    }

    void remove(ConnectedBot bot) {
        bots.remove(bot.name(), bot);
    }

    Collection<ConnectedBot> all() {
        return bots.values();
    }
}
