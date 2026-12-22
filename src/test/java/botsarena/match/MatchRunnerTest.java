package botsarena.match;

import static org.junit.jupiter.api.Assertions.*;

import botsarena.game.Game;
import botsarena.game.GameConfig;
import botsarena.game.Move;
import botsarena.game.Player;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class MatchRunnerTest {

    private static final GameConfig BOARD = new GameConfig(5, 5, 30);
    private static final Duration SHORT = Duration.ofMillis(50);
    /** Long enough that a test waiting for it would hit its time assertion. */
    private static final Duration LONG = Duration.ofSeconds(10);

    @Test
    void healthyBotsPlayAllTurnsAndLargerTerritoryWins() throws Exception {
        MatchResult result = play(LONG, answering(Move.STAY), answering(Move.UP));

        assertEquals(EndReason.TURNS_PLAYED, result.reason());
        assertEquals(Player.B, result.winner());
        assertEquals(30, result.moves().size());
        assertEquals(new TurnMoves(Move.STAY, Move.UP), result.moves().getFirst());
    }

    @Test
    void equalTerritoryIsADraw() throws Exception {
        MatchResult result = play(LONG, answering(Move.STAY), answering(Move.STAY));

        assertEquals(EndReason.TURNS_PLAYED, result.reason());
        assertNull(result.winner());
    }

    @Test
    void silentBotStandsStillAndForfeitsAfterFiveTurns() throws Exception {
        MatchResult result = play(SHORT, silent(), answering(Move.STAY));

        assertEquals(EndReason.MISSED_TURNS, result.reason());
        assertEquals(Player.B, result.winner());
        assertEquals(5, result.moves().size());
        assertTrue(result.moves().stream().allMatch(turn -> turn.a() == Move.STAY));
    }

    @Test
    void botAnsweringAfterTheDeadlineForfeits() throws Exception {
        BotSession late = bot((session, request) -> Thread.startVirtualThread(() -> {
            sleep(SHORT.multipliedBy(3));
            session.onMove(request.matchId(), request.turn(), Move.UP);
        }));

        MatchResult result = play(SHORT, answering(Move.STAY), late);

        assertEquals(EndReason.MISSED_TURNS, result.reason());
        assertEquals(Player.A, result.winner());
        assertTrue(result.moves().stream().allMatch(turn -> turn.b() == Move.STAY));
    }

    @Test
    void moveForAnEarlierTurnIsIgnored() throws Exception {
        BotSession oneTurnBehind = bot((session, request) ->
                session.onMove(request.matchId(), request.turn() - 1, Move.RIGHT));

        MatchResult result = play(SHORT, oneTurnBehind, answering(Move.STAY));

        assertEquals(EndReason.MISSED_TURNS, result.reason());
        assertTrue(result.moves().stream().allMatch(turn -> turn.a() == Move.STAY));
    }

    @Test
    void staleMoveDoesNotSpoilTheCorrectOne() throws Exception {
        BotSession bot = bot((session, request) -> {
            session.onMove(request.matchId(), request.turn() - 1, Move.LEFT);
            session.onMove("another-match", request.turn(), Move.LEFT);
            session.onMove(request.matchId(), request.turn(), Move.DOWN);
        });

        MatchResult result = play(LONG, bot, answering(Move.STAY));

        assertTrue(result.moves().stream().allMatch(turn -> turn.a() == Move.DOWN));
    }

    @Test
    void onlyTheFirstMoveInATurnCounts() throws Exception {
        BotSession bot = bot((session, request) -> {
            session.onMove(request.matchId(), request.turn(), Move.DOWN);
            session.onMove(request.matchId(), request.turn(), Move.RIGHT);
        });

        MatchResult result = play(LONG, bot, answering(Move.STAY));

        assertTrue(result.moves().stream().allMatch(turn -> turn.a() == Move.DOWN));
    }

    @Test
    void garbageCountsAsAMissedTurnWithoutWaitingForTheDeadline() {
        BotSession garbage = bot((session, request) -> session.onInvalidMessage());

        MatchResult result = assertTimeout(Duration.ofSeconds(5),
                () -> play(LONG, garbage, answering(Move.STAY)));

        assertEquals(EndReason.MISSED_TURNS, result.reason());
        assertEquals(Player.B, result.winner());
        assertEquals(5, result.moves().size());
    }

    @Test
    void oneCorrectMoveResetsTheMissedTurnCounter() throws Exception {
        BotSession recovering = bot((session, request) -> {
            if (request.turn() % 5 == 4) {
                session.onMove(request.matchId(), request.turn(), Move.STAY);
            } else {
                session.onInvalidMessage();
            }
        });

        MatchResult result = play(LONG, recovering, answering(Move.STAY));

        assertEquals(EndReason.TURNS_PLAYED, result.reason());
    }

    @Test
    void disconnectingLosesAtOnceEvenWithALargerTerritory() {
        BotSession leaving = bot((session, request) -> {
            if (request.turn() == 3) {
                session.onDisconnect();
            } else {
                session.onMove(request.matchId(), request.turn(), Move.DOWN);
            }
        });

        MatchResult result = assertTimeout(Duration.ofSeconds(5),
                () -> play(LONG, leaving, answering(Move.STAY)));

        assertEquals(EndReason.DISCONNECTED, result.reason());
        assertEquals(Player.B, result.winner());
        assertEquals(Player.A, result.finalState().leader());
    }

    @Test
    void botDisconnectedBeforeTheMatchLoses() throws Exception {
        BotSession gone = answering(Move.STAY);
        gone.onDisconnect();

        MatchResult result = play(LONG, answering(Move.STAY), gone);

        assertEquals(EndReason.DISCONNECTED, result.reason());
        assertEquals(Player.A, result.winner());
    }

    @Test
    void failureToSendCountsAsADisconnection() throws Exception {
        BotSession broken = bot((session, request) -> {
            throw new IllegalStateException("connection reset");
        });

        MatchResult result = play(LONG, broken, answering(Move.STAY));

        assertEquals(EndReason.DISCONNECTED, result.reason());
        assertEquals(Player.B, result.winner());
    }

    @Test
    void itIsADrawWhenBothBotsFailInTheSameTurn() throws Exception {
        MatchResult result = play(SHORT, silent(), silent());

        assertEquals(EndReason.MISSED_TURNS, result.reason());
        assertNull(result.winner());
    }

    @Test
    void bothBotsShareOneDeadline() throws Exception {
        Duration limit = Duration.ofMillis(200);
        long start = System.nanoTime();
        play(limit, silent(), silent());
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        assertTrue(elapsed.compareTo(limit.multipliedBy(5)) >= 0, "too short: " + elapsed);
        assertTrue(elapsed.compareTo(limit.multipliedBy(8)) < 0, "waited one by one: " + elapsed);
    }

    @Test
    void recordedMovesReproduceTheFinalState() throws Exception {
        MatchResult result = play(SHORT, answering(Move.DOWN), silent());

        Game replay = new Game(BOARD);
        result.moves().forEach(turn -> replay.play(turn.a(), turn.b()));

        assertEquals(result.finalState(), replay.state());
    }

    private static MatchResult play(Duration limit, BotSession a, BotSession b)
            throws InterruptedException {
        return new MatchRunner("match-1", new MatchRules(BOARD, limit, 5), a, b).run();
    }

    private static BotSession answering(Move move) {
        return bot((session, request) -> session.onMove(request.matchId(), request.turn(), move));
    }

    private static BotSession silent() {
        return bot((session, request) -> { });
    }

    private static BotSession bot(BiConsumer<BotSession, TurnRequest> behaviour) {
        AtomicReference<BotSession> self = new AtomicReference<>();
        self.set(new BotSession("test-bot", request -> behaviour.accept(self.get(), request)));
        return self.get();
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
