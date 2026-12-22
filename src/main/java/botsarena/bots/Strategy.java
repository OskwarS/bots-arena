package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;

/** The "brain" of a bot. */
@FunctionalInterface
public interface Strategy {

    Move choose(Player me, GameState state);
}
