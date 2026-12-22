package botsarena.match;

import botsarena.game.GameState;
import botsarena.game.Player;
import java.util.List;

/** @param winner the winning player, or null for a draw */
public record MatchResult(Player winner, EndReason reason, List<TurnMoves> moves, GameState finalState) {

    public MatchResult {
        moves = List.copyOf(moves);
    }
}
