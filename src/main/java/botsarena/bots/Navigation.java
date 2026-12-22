package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;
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

    static Optional<Position> nearest(GameState state, Position from, Predicate<Position> wanted) {
        Position nearest = null;
        int shortest = Integer.MAX_VALUE;
        for (int y = 0; y < state.rows().size(); y++) {
            for (int x = 0; x < state.rows().get(y).length(); x++) {
                Position cell = new Position(x, y);
                int distance = Math.abs(x - from.x()) + Math.abs(y - from.y());
                if (distance < shortest && wanted.test(cell)) {
                    nearest = cell;
                    shortest = distance;
                }
            }
        }
        return Optional.ofNullable(nearest);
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
