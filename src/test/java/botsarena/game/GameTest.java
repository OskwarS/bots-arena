package botsarena.game;

import static botsarena.game.Move.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class GameTest {

    private static Game game(int width, int height) {
        return new Game(new GameConfig(width, height, 100));
    }

    @Test
    void playersStartInOppositeCornersOwningTheirCells() {
        GameState state = new Game(GameConfig.STANDARD).state();

        assertEquals(new Position(0, 0), state.positionA());
        assertEquals(new Position(19, 19), state.positionB());
        assertEquals(Player.A, state.ownerAt(new Position(0, 0)));
        assertEquals(Player.B, state.ownerAt(new Position(19, 19)));
        assertNull(state.ownerAt(new Position(5, 5)));
        assertEquals(0, state.turn());
    }

    @Test
    void movingClaimsTheNewCellAndKeepsTheOldOne() {
        Game game = game(5, 5);
        game.play(RIGHT, UP);

        GameState state = game.state();
        assertEquals(new Position(1, 0), state.positionA());
        assertEquals(new Position(4, 3), state.positionB());
        assertEquals(2, state.score(Player.A));
        assertEquals(2, state.score(Player.B));
        assertEquals(1, state.turn());
    }

    @Test
    void enteringAnOpponentsCellTakesItOver() {
        Game game = game(4, 1);
        game.play(STAY, LEFT);  // B claims x=2
        game.play(RIGHT, RIGHT); // A claims x=1, B returns to x=3
        game.play(RIGHT, STAY);  // A takes x=2 from B

        assertEquals(Player.A, game.state().ownerAt(new Position(2, 0)));
        assertEquals(3, game.state().score(Player.A));
        assertEquals(1, game.state().score(Player.B));
    }

    @Test
    void movingIntoAWallMeansStaying() {
        Game game = game(5, 5);
        game.play(LEFT, DOWN);
        game.play(UP, RIGHT);

        assertEquals(new Position(0, 0), game.state().positionA());
        assertEquals(new Position(4, 4), game.state().positionB());
    }

    @Test
    void nobodyMovesWhenBothWantTheSameCell() {
        Game game = game(3, 1);
        game.play(RIGHT, LEFT);

        assertEquals(new Position(0, 0), game.state().positionA());
        assertEquals(new Position(2, 0), game.state().positionB());
        assertNull(game.state().ownerAt(new Position(1, 0)));
    }

    @Test
    void cannotEnterACellWhereTheOpponentStays() {
        Game game = game(2, 1);
        game.play(RIGHT, STAY);
        assertEquals(new Position(0, 0), game.state().positionA());

        game.play(RIGHT, RIGHT); // B is held in place by the wall
        assertEquals(new Position(0, 0), game.state().positionA());
        assertEquals(new Position(1, 0), game.state().positionB());
    }

    @Test
    void playersMaySwapPlaces() {
        Game game = game(2, 1);
        game.play(RIGHT, LEFT);

        assertEquals(new Position(1, 0), game.state().positionA());
        assertEquals(new Position(0, 0), game.state().positionB());
        assertEquals(Player.A, game.state().ownerAt(new Position(1, 0)));
        assertEquals(Player.B, game.state().ownerAt(new Position(0, 0)));
    }

    @Test
    void largerTerritoryLeadsAndEqualTerritoryIsADraw() {
        Game game = game(5, 5);
        assertNull(game.state().leader());

        game.play(STAY, UP);
        assertEquals(Player.B, game.state().leader());
    }

    @Test
    void gameEndsAfterTheConfiguredNumberOfTurns() {
        Game game = new Game(new GameConfig(5, 5, 2));
        game.play(RIGHT, LEFT);
        assertFalse(game.isFinished());
        game.play(RIGHT, LEFT);
        assertTrue(game.isFinished());

        assertThrows(IllegalStateException.class, () -> game.play(STAY, STAY));
    }

    @Test
    void earlierSnapshotsDoNotChangeWhenTheGameContinues() {
        Game game = game(5, 5);
        GameState before = game.state();
        game.play(RIGHT, LEFT);

        assertNull(before.ownerAt(new Position(1, 0)));
        assertEquals(1, before.score(Player.A));
    }

    @Test
    void sameMovesAlwaysProduceTheSameStateEveryTurn() {
        Game first = new Game(GameConfig.STANDARD);
        Game second = new Game(GameConfig.STANDARD);
        Random random = new Random(42);

        while (!first.isFinished()) {
            Move a = Move.values()[random.nextInt(Move.values().length)];
            Move b = Move.values()[random.nextInt(Move.values().length)];
            first.play(a, b);
            second.play(a, b);

            assertEquals(first.state(), second.state());
            assertNotEquals(first.state().positionA(), first.state().positionB());
        }
        assertEquals(200, first.state().turn());
    }

    @Test
    void rejectsABoardWithoutRoomForTwoPlayers() {
        assertThrows(IllegalArgumentException.class, () -> new GameConfig(1, 1, 10));
        assertThrows(IllegalArgumentException.class, () -> new GameConfig(0, 5, 10));
        assertThrows(IllegalArgumentException.class, () -> new GameConfig(5, 5, 0));
    }
}
