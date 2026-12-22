package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;
import java.util.concurrent.ThreadLocalRandom;

/** Walks to the nearest cell it does not own yet. */
public final class GreedyStrategy implements Strategy {

    @Override
    public Move choose(Player me, GameState state) {
        Position from = me == Player.A ? state.positionA() : state.positionB();
        Position target = nearestNotOwned(me, state, from);
        int dx = target.x() - from.x();
        int dy = target.y() - from.y();
        if (dx == 0 && dy == 0) {
            return Move.STAY;
        }
        // Random when both directions help, so two greedy bots do not block each other forever.
        boolean horizontal = dy == 0 || (dx != 0 && ThreadLocalRandom.current().nextBoolean());
        if (horizontal) {
            return dx > 0 ? Move.RIGHT : Move.LEFT;
        }
        return dy > 0 ? Move.DOWN : Move.UP;
    }

    private static Position nearestNotOwned(Player me, GameState state, Position from) {
        Position nearest = from;
        int shortest = Integer.MAX_VALUE;
        for (int y = 0; y < state.rows().size(); y++) {
            for (int x = 0; x < state.rows().get(y).length(); x++) {
                Position cell = new Position(x, y);
                int distance = Math.abs(x - from.x()) + Math.abs(y - from.y());
                if (distance < shortest && state.ownerAt(cell) != me) {
                    nearest = cell;
                    shortest = distance;
                }
            }
        }
        return nearest;
    }
}
