package botsarena.server;

import botsarena.match.MatchRules;
import java.time.Duration;

/**
 * @param port 0 picks any free port
 * @param pingInterval a bot that does not answer a ping before the next one is disconnected
 * @param startDelay how long viewers see the starting positions before the first turn
 * @param matchBreak how long both bots rest after a match
 */
public record ServerConfig(
        int port, String botKey, MatchRules rules, Duration pingInterval,
        Duration startDelay, Duration matchBreak) {

    public ServerConfig {
        if (botKey == null || botKey.isBlank()) {
            throw new IllegalArgumentException("Bot key is required (set BOT_KEY)");
        }
    }
}
