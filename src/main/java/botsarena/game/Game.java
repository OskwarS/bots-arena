package botsarena.game;

import java.util.Arrays;
import java.util.List;

/**
 * The rules of the game. Knows nothing about networking, time or storage.
 *
 * <p>Deterministic: the same moves always produce the same states, which is what replays rely on.
 * Not thread-safe: a game belongs to the single thread that runs the match.
 */
public final class Game {

    private final GameConfig config;
    private final char[][] board;
    private Position positionA;
    private Position positionB;
    private int turn;

    public Game(GameConfig config) {
        this.config = config;
        this.board = new char[config.height()][config.width()];
        for (char[] row : board) {
            Arrays.fill(row, GameState.FREE);
        }
        positionA = new Position(0, 0);
        positionB = new Position(config.width() - 1, config.height() - 1);
        claimCurrentCells();
    }

    /** Plays one turn in which both players move at the same time. */
    public void play(Move moveA, Move moveB) {
        if (isFinished()) {
            throw new IllegalStateException("The game is already finished");
        }
        Position targetA = target(positionA, moveA);
        Position targetB = target(positionB, moveB);
        if (!targetA.equals(targetB)) {
            positionA = targetA;
            positionB = targetB;
        }
        claimCurrentCells();
        turn++;
    }

    public boolean isFinished() {
        return turn >= config.turns();
    }

    public GameState state() {
        List<String> rows = Arrays.stream(board).map(String::new).toList();
        return new GameState(turn, positionA, positionB, rows);
    }

    private Position target(Position from, Move move) {
        Position target = from.moved(move);
        return config.contains(target) ? target : from;
    }

    private void claimCurrentCells() {
        board[positionA.y()][positionA.x()] = Player.A.symbol;
        board[positionB.y()][positionB.x()] = Player.B.symbol;
    }
}
