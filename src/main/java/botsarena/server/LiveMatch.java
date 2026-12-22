package botsarena.server;

import botsarena.game.GameState;
import botsarena.match.MatchResult;

/** @param result null while the match is still being played */
record LiveMatch(String id, String botA, String botB, GameState state,
        int missedA, int missedB, MatchResult result) {
}
