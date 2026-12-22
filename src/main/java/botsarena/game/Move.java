package botsarena.game;

public enum Move {
    UP(0, -1),
    DOWN(0, 1),
    LEFT(-1, 0),
    RIGHT(1, 0),
    STAY(0, 0);

    final int dx;
    final int dy;

    Move(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
    }
}
