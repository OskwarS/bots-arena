package botsarena.storage;

import botsarena.game.Player;
import botsarena.match.EndReason;
import java.time.Instant;

/** @param winner null for a draw */
public record MatchSummary(String id, String botA, String botB, Player winner, EndReason reason,
        int scoreA, int scoreB, int turns, Instant finishedAt) {
}
