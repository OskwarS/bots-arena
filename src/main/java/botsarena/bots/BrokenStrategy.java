package botsarena.bots;

import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Plays like the greedy bot but hangs from time to time, on purpose: it shows that the arena
 * handles faulty bots. A short hang costs one or two turns, a long one costs the match.
 */
public final class BrokenStrategy implements Strategy {

    private static final double SHORT_HANG_CHANCE = 0.03;
    private static final double LONG_HANG_CHANCE = 0.005;

    private final Strategy healthy = new SidesteppingStrategy(new GreedyStrategy());

    @Override
    public Move choose(Player me, GameState state) {
        double dice = ThreadLocalRandom.current().nextDouble();
        if (dice < LONG_HANG_CHANCE) {
            hang(2000);
        } else if (dice < LONG_HANG_CHANCE + SHORT_HANG_CHANCE) {
            hang(150);
        }
        return healthy.choose(me, state);
    }

    private static void hang(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
