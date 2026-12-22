package botsarena.storage;

import botsarena.game.Move;
import botsarena.match.TurnMoves;
import java.util.ArrayList;
import java.util.List;

/** Writes moves as text, two letters per turn: "RU" means A went right and B went up. */
final class MoveCodec {

    private MoveCodec() {
    }

    static String encode(List<TurnMoves> moves) {
        StringBuilder text = new StringBuilder(moves.size() * 2);
        for (TurnMoves turn : moves) {
            text.append(letter(turn.a())).append(letter(turn.b()));
        }
        return text.toString();
    }

    static List<TurnMoves> decode(String text) {
        List<TurnMoves> moves = new ArrayList<>(text.length() / 2);
        for (int i = 0; i < text.length(); i += 2) {
            moves.add(new TurnMoves(move(text.charAt(i)), move(text.charAt(i + 1))));
        }
        return moves;
    }

    private static char letter(Move move) {
        return switch (move) {
            case UP -> 'U';
            case DOWN -> 'D';
            case LEFT -> 'L';
            case RIGHT -> 'R';
            case STAY -> 'S';
        };
    }

    private static Move move(char letter) {
        return switch (letter) {
            case 'U' -> Move.UP;
            case 'D' -> Move.DOWN;
            case 'L' -> Move.LEFT;
            case 'R' -> Move.RIGHT;
            case 'S' -> Move.STAY;
            default -> throw new IllegalArgumentException("Unknown move: " + letter);
        };
    }
}
