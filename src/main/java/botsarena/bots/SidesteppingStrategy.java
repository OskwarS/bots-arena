package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Lets two bots get out of each other's way, like people who meet in a narrow corridor.
 *
 * <p>When both want the only cell between them, neither may enter it. Bots that always repeat their
 * best move would then stand still until the match ends, so close to the opponent the wrapped
 * strategy is sometimes replaced with a random move.
 */
final class SidesteppingStrategy implements Strategy {

    private static final double SIDESTEP_CHANCE = 0.2;

    private final Strategy strategy;
    private final Strategy random = new RandomStrategy();

    SidesteppingStrategy(Strategy strategy) {
        this.strategy = strategy;
    }

    @Override
    public Move choose(Player me, GameState state) {
        boolean mayCollide =
                Navigation.distance(state.positionA(), state.positionB()) <= 2;
        if (mayCollide && ThreadLocalRandom.current().nextDouble() < SIDESTEP_CHANCE) {
            return random.choose(me, state);
        }
        return strategy.choose(me, state);
    }
}
