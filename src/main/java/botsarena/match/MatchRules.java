package botsarena.match;

import botsarena.game.GameConfig;
import java.time.Duration;

/**
 * @param maxMissedTurns how many turns in a row a bot may miss before it forfeits
 * @param turnPause a break after each turn, so that people can follow; not part of the turn limit
 */
public record MatchRules(
        GameConfig game, Duration turnLimit, int maxMissedTurns, Duration turnPause) {

    public static final MatchRules STANDARD = new MatchRules(
            GameConfig.STANDARD, Duration.ofMillis(100), 5, Duration.ofMillis(100));
}
