package botsarena.game;

/** A cell on the board; (0, 0) is the top left corner. */
public record Position(int x, int y) {

    Position moved(Move move) {
        return new Position(x + move.dx, y + move.dy);
    }
}
