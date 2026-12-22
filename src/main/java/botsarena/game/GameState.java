package botsarena.game;

import java.util.List;

/**
 * Immutable snapshot of a game, safe to hand over to other threads.
 *
 * @param rows the board from top to bottom: 'A' and 'B' are owned cells, '.' is a free one
 */
public record GameState(int turn, Position positionA, Position positionB, List<String> rows) {

    static final char FREE = '.';

    public GameState {
        rows = List.copyOf(rows);
    }

    /** Returns the owner of the cell, or null when it is free. */
    public Player ownerAt(Position position) {
        char symbol = rows.get(position.y()).charAt(position.x());
        for (Player player : Player.values()) {
            if (player.symbol == symbol) {
                return player;
            }
        }
        return null;
    }

    public int score(Player player) {
        return (int) rows.stream()
                .flatMapToInt(String::chars)
                .filter(symbol -> symbol == player.symbol)
                .count();
    }

    /** Returns the player with the larger territory, or null when both are equal. */
    public Player leader() {
        int difference = score(Player.A) - score(Player.B);
        if (difference == 0) {
            return null;
        }
        return difference > 0 ? Player.A : Player.B;
    }
}
