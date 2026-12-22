package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;

/** Fills the board row by row, starting from its own side. */
public final class SweeperStrategy implements Strategy {

    @Override
    public Move choose(Player me, GameState state) {
        Position from = Navigation.positionOf(me, state);
        int height = state.rows().size();
        for (int i = 0; i < height; i++) {
            int row = me == Player.A ? i : height - 1 - i;
            var target = Navigation.nearest(state, from,
                    cell -> cell.y() == row && state.ownerAt(cell) != me);
            if (target.isPresent()) {
                return Navigation.step(from, target.get());
            }
        }
        return Move.STAY;
    }
}
