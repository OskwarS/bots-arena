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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class StrategiesTest {

    @Test
    void hunterPrefersTheOpponentsCellsOverCloserFreeOnes() {
        GameState state = new GameState(0, new Position(2, 0), new Position(8, 0), List.of("..A.BBBBB"));
        assertEquals(Move.RIGHT, new HunterStrategy().choose(Player.A, state));
        GameState mirrored = new GameState(0, new Position(6, 0), new Position(0, 0), List.of("BBBBB.A.."));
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

    /**
     * Two bots wanting the same cell used to stand still until the match ended. In some pairs it
     * happened in one match out of a hundred, hence so many games.
     */
    @ParameterizedTest
    @CsvSource({"greedy,greedy", "greedy,hunter", "greedy,sweeper", "hunter,hunter",
        "hunter,sweeper", "sweeper,sweeper"})
    void botsDoNotBlockEachOtherForLong(String a, String b) {
        for (int i = 0; i < 300; i++) {
            Strategy botA = Strategies.byName(a);
            Strategy botB = Strategies.byName(b);
            Game game = new Game(GameConfig.STANDARD);
            int standstill = 0;
            while (!game.isFinished()) {
                GameState before = game.state();
                game.play(botA.choose(Player.A, before), botB.choose(Player.B, before));
                GameState after = game.state();
                boolean nobodyMoved = before.positionA().equals(after.positionA())
                        && before.positionB().equals(after.positionB());
                standstill = nobodyMoved ? standstill + 1 : 0;
                assertTrue(standstill < 50, "blocked at " + after.positionA() + after.positionB());
            }
        }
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
