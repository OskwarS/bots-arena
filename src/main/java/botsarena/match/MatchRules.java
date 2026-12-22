package botsarena.match;

import botsarena.game.GameConfig;
import java.time.Duration;

/** @param maxMissedTurns how many turns in a row a bot may miss before it forfeits */
public record MatchRules(GameConfig game, Duration turnLimit, int maxMissedTurns) {

    public static final MatchRules STANDARD =
            new MatchRules(GameConfig.STANDARD, Duration.ofMillis(100), 5);
}
