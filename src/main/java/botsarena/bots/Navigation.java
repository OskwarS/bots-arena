package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** Finding cells and walking to them, shared by the strategies. */
final class Navigation {

    private Navigation() {
    }

    static Position positionOf(Player player, GameState state) {
        return player == Player.A ? state.positionA() : state.positionB();
    }

    /**
     * Picks at random among equally near cells. With a fixed order two bots would keep choosing
     * the same cell, and since neither may enter it, both would stand still until the match ends.
     */
    static Optional<Position> nearest(GameState state, Position from, Predicate<Position> wanted) {
        List<Position> nearest = new ArrayList<>();
        int shortest = Integer.MAX_VALUE;
        for (int y = 0; y < state.rows().size(); y++) {
            for (int x = 0; x < state.rows().get(y).length(); x++) {
                Position cell = new Position(x, y);
                int distance = distance(from, cell);
                if (distance > shortest || !wanted.test(cell)) {
                    continue;
                }
                if (distance < shortest) {
                    nearest.clear();
                    shortest = distance;
                }
                nearest.add(cell);
            }
        }
        if (nearest.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(nearest.get(ThreadLocalRandom.current().nextInt(nearest.size())));
    }

    /**
     * Like {@link #nearest}, but only cells closer to me than to the opponent. Without this, two
     * bots that meet keep taking the same few cells from each other until the match ends.
     */
    static Optional<Position> nearestReachedFirst(
            GameState state, Player me, Predicate<Position> wanted) {
        Position mine = positionOf(me, state);
        Position theirs = positionOf(me == Player.A ? Player.B : Player.A, state);
        return nearest(state, mine,
                cell -> wanted.test(cell) && distance(mine, cell) < distance(theirs, cell));
    }

    private static int distance(Position a, Position b) {
        return Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y());
    }

    static Move step(Position from, Position target) {
        int dx = target.x() - from.x();
        int dy = target.y() - from.y();
        if (dx == 0 && dy == 0) {
            return Move.STAY;
        }
        // Random when both directions help, so two bots do not block each other forever.
        boolean horizontal = dy == 0 || (dx != 0 && ThreadLocalRandom.current().nextBoolean());
        if (horizontal) {
            return dx > 0 ? Move.RIGHT : Move.LEFT;
        }
        return dy > 0 ? Move.DOWN : Move.UP;
    }
}
