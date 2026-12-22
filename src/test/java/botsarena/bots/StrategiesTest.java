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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StrategiesTest {

    @Test
    void hunterPrefersTheOpponentsCellsOverCloserFreeOnes() {
        GameState state = new GameState(0, new Position(2, 0), new Position(5, 0), List.of("..A.BB"));
        assertEquals(Move.RIGHT, new HunterStrategy().choose(Player.A, state));
        GameState mirrored = new GameState(0, new Position(3, 0), new Position(0, 0), List.of("BB.A.."));
        assertEquals(Move.LEFT, new HunterStrategy().choose(Player.A, mirrored));
    }

    @Test
    void sweeperFinishesARowBeforeStartingTheNext() {
        GameState state = new GameState(0, new Position(1, 0), new Position(2, 1), List.of("AA.", "..B"));
        assertEquals(Move.RIGHT, new SweeperStrategy().choose(Player.A, state));
        GameState rowDone = new GameState(0, new Position(2, 0), new Position(2, 2),
                List.of("AAA", "...", "..B"));
        assertEquals(Move.DOWN, new SweeperStrategy().choose(Player.A, rowDone));
    }

    @ParameterizedTest
    @ValueSource(strings = {"greedy", "hunter", "sweeper"})
    void beatsARandomBotOnBothSides(String name) {
        for (Player side : Player.values()) {
            Strategy tested = Strategies.byName(name);
            Strategy random = Strategies.byName("random");
            Game game = new Game(GameConfig.STANDARD);
            while (!game.isFinished()) {
                GameState state = game.state();
                Move a = (side == Player.A ? tested : random).choose(Player.A, state);
                Move b = (side == Player.B ? tested : random).choose(Player.B, state);
                game.play(a, b);
            }
            assertEquals(side, game.state().leader());
        }
    }

    @Test
    void unknownStrategyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Strategies.byName("genius"));
    }
}
