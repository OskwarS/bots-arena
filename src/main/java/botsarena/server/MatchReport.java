package botsarena.server;

import botsarena.game.GameConfig;
import botsarena.match.MatchResult;
import java.time.Instant;

/** A finished match with everything needed to save and replay it. */
public record MatchReport(String matchId, String botA, String botB,
        GameConfig game, Instant finishedAt, MatchResult result) {
}
