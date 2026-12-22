package botsarena.storage;

import botsarena.game.GameConfig;
import botsarena.match.TurnMoves;
import java.util.List;

/** A match with its moves, ready to be replayed. */
public record SavedMatch(MatchSummary summary, GameConfig game, List<TurnMoves> moves) {
}
