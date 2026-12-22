package botsarena.bots;

import static org.junit.jupiter.api.Assertions.*;

import botsarena.game.Game;
import botsarena.game.GameConfig;
import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;
import java.util.List;
import org.junit.jupiter.api.Test;

class GreedyStrategyTest {

    private final Strategy greedy = new GreedyStrategy();

    @Test
    void walksTowardsTheNearestCellItDoesNotOwn() {
        GameState state = new GameState(0, new Position(1, 0), new Position(5, 0), List.of("AAA..B"));
        assertEquals(Move.RIGHT, greedy.choose(Player.A, state));
        assertEquals(Move.LEFT, greedy.choose(Player.B, state));
    }

    @Test
    void staysWhenItOwnsEverything() {
        GameState state = new GameState(0, new Position(0, 0), new Position(1, 0), List.of("AA"));
        assertEquals(Move.STAY, greedy.choose(Player.A, state));
    }

    @Test
    void beatsAnOpponentThatStandsStill() {
        Game game = new Game(new GameConfig(10, 10, 100));
        while (!game.isFinished()) {
            game.play(greedy.choose(Player.A, game.state()), Move.STAY);
        }
        assertTrue(game.state().score(Player.A) > 80, "score: " + game.state().score(Player.A));
    }
}
