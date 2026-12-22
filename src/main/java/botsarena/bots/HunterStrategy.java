package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;

/** Takes over the opponent's cells, which changes the score difference by two instead of one. */
public final class HunterStrategy implements Strategy {

    @Override
    public Move choose(Player me, GameState state) {
        Player opponent = me == Player.A ? Player.B : Player.A;
        Position from = Navigation.positionOf(me, state);
        return Navigation.nearest(state, from, cell -> state.ownerAt(cell) == opponent)
                .map(target -> Navigation.step(from, target))
                .orElse(Move.STAY);
    }
}
