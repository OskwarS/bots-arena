package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;

/** Walks to the nearest cell it does not own yet. */
public final class GreedyStrategy implements Strategy {

    @Override
    public Move choose(Player me, GameState state) {
        Position from = Navigation.positionOf(me, state);
        return Navigation.nearestReachedFirst(state, me, cell -> state.ownerAt(cell) != me)
                .or(() -> Navigation.nearest(state, from, cell -> state.ownerAt(cell) != me))
                .map(target -> Navigation.step(from, target))
                .orElse(Move.STAY);
    }
}
