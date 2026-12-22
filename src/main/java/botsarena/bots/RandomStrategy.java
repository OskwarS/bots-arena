package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import java.util.concurrent.ThreadLocalRandom;

/** Moves blindly; a baseline every other bot should beat. */
public final class RandomStrategy implements Strategy {

    @Override
    public Move choose(Player me, GameState state) {
        Move[] moves = Move.values();
        return moves[ThreadLocalRandom.current().nextInt(moves.length)];
    }
}
