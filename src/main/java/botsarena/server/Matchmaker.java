package botsarena.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Keeps bots that are free and pairs them. A bot is either here or in a match, never both, because
 * it is removed from the free list in the same locked step that starts its match.
 */
final class Matchmaker<T extends Contestant> {

    private final BiConsumer<T, T> startMatch;
    /** From the longest waiting to the newest. */
    private final List<T> free = new ArrayList<>();
    /** The number of the last match of each pair; pairs are kept by name to survive reconnects. */
    private final Map<Set<String>, Long> lastMeeting = new HashMap<>();
    private long matchCount;

    /** @param startMatch called with a lock held, so it must only hand the match to another thread */
    Matchmaker(BiConsumer<T, T> startMatch) {
        this.startMatch = startMatch;
    }

    /**
     * Adds free bots. Both players of a finished match should enter together: entering one by one,
     * the first would always be paired before the second gets a chance.
     */
    synchronized void enter(List<T> bots) {
        for (T bot : bots) {
            // A bot may have left during its match. It is marked as disconnected before leave()
            // is called, so it is either skipped here or removed by leave() later.
            if (bot.isConnected()) {
                free.add(bot);
            }
        }
        while (free.size() >= 2) {
            T first = free.removeFirst();
            T opponent = free.stream()
                    .min(Comparator.comparingLong(other -> lastMeeting(first, other)))
                    .orElseThrow();
            free.remove(opponent);
            lastMeeting.put(Set.of(first.name(), opponent.name()), ++matchCount);
            startMatch.accept(first, opponent);
        }
    }

    synchronized void leave(T bot) {
        free.remove(bot);
    }

    private long lastMeeting(T first, T second) {
        return lastMeeting.getOrDefault(Set.of(first.name(), second.name()), 0L);
    }
}
