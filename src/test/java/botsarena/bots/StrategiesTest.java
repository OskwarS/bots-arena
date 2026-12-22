package botsarena.bots;

import static org.junit.jupiter.api.Assertions.*;

import botsarena.game.Game;
import botsarena.game.GameConfig;
import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.game.Position;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

    /** Bots used to meet, swap places until the last turn and leave most of the board empty. */
    @ParameterizedTest
    @CsvSource({"greedy,greedy", "greedy,hunter", "hunter,hunter", "hunter,sweeper"})
    void botsDoNotGetStuckOnEachOther(String a, String b) {
        for (int i = 0; i < 20; i++) {
            Strategy botA = Strategies.byName(a);
            Strategy botB = Strategies.byName(b);
            Game game = new Game(GameConfig.STANDARD);
            Set<Position> visitedLate = new HashSet<>();
            while (!game.isFinished()) {
                GameState state = game.state();
                if (state.turn() >= 140) {
                    visitedLate.add(state.positionA());
                    visitedLate.add(state.positionB());
                }
                game.play(botA.choose(Player.A, state), botB.choose(Player.B, state));
            }
            assertTrue(visitedLate.size() >= 15, "stuck on " + visitedLate);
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
