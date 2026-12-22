package botsarena.storage;

import static org.junit.jupiter.api.Assertions.*;

import botsarena.game.Game;
import botsarena.game.GameConfig;
import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.match.EndReason;
import botsarena.match.MatchResult;
import botsarena.match.Replay;
import botsarena.match.TurnMoves;
import botsarena.server.MatchReport;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArenaStoreTest {

    private static final GameConfig BOARD = new GameConfig(6, 4, 40);
    private static final Instant TIME = Instant.parse("2026-12-22T18:00:00Z");

    @TempDir
    Path folder;
    private ArenaStore store;

    @BeforeEach
    void open() {
        store = new ArenaStore(file(), 1000);
    }

    @AfterEach
    void close() {
        store.close();
    }

    @Test
    void newArenaIsEmpty() {
        assertEquals(List.of(), store.ranking());
        assertEquals(List.of(), store.recentMatches(10));
        assertTrue(store.findMatch("missing").isEmpty());
    }

    @Test
    void savingAMatchUpdatesTheRanking() {
        store.save(report("m1", "ann", "bob", Player.B));

        assertEquals(List.of(
                new RankingEntry("bob", 1016, 1, 0, 0),
                new RankingEntry("ann", 984, 0, 0, 1)), store.ranking());
    }

    @Test
    void drawIsCountedForBothBots() {
        store.save(report("m1", "ann", "bob", null));

        assertEquals(List.of(
                new RankingEntry("ann", 1000, 0, 1, 0),
                new RankingEntry("bob", 1000, 0, 1, 0)), store.ranking());
    }

    @Test
    void nextMatchStartsFromTheCurrentRatings() {
        store.save(report("m1", "ann", "bob", Player.A));
        store.save(report("m2", "ann", "bob", Player.A));

        double expected = 1016 + Elo.gain(1016, 984, 1);
        assertEquals(expected, store.ranking().getFirst().rating(), 1e-9);
    }

    @Test
    void everythingSurvivesARestart() {
        store.save(report("m1", "ann", "bob", Player.A));
        List<RankingEntry> ranking = store.ranking();
        SavedMatch match = store.findMatch("m1").orElseThrow();

        store.close();
        open();

        assertEquals(ranking, store.ranking());
        assertEquals(match, store.findMatch("m1").orElseThrow());
    }

    @Test
    void replayOfASavedMatchEndsInTheSameState() {
        MatchReport report = report("m1", "ann", "bob", Player.A);
        store.save(report);

        SavedMatch saved = store.findMatch("m1").orElseThrow();
        List<GameState> states = Replay.states(saved.game(), saved.moves());

        assertEquals(report.result().moves(), saved.moves());
        assertEquals(41, states.size(), "the initial state and one after every turn");
        assertEquals(new Game(BOARD).state(), states.getFirst());
        assertEquals(report.result().finalState(), states.getLast());
    }

    @Test
    void summaryDescribesTheMatch() {
        MatchReport report = report("m1", "ann", "bob", null);
        store.save(report);

        GameState end = report.result().finalState();
        assertEquals(List.of(new MatchSummary("m1", "ann", "bob", null, EndReason.TURNS_PLAYED,
                        end.score(Player.A), end.score(Player.B), 40, TIME)),
                store.recentMatches(10));
    }

    @Test
    void recentMatchesStartFromTheNewestAndRespectTheLimit() {
        for (int i = 1; i <= 5; i++) {
            store.save(report("m" + i, "ann", "bob", null));
        }
        assertEquals(List.of("m5", "m4"),
                store.recentMatches(2).stream().map(MatchSummary::id).toList());
    }

    @Test
    void oldMatchesAreRemovedButStillCountInTheRanking() {
        store.close();
        store = new ArenaStore(file(), 3);
        for (int i = 1; i <= 5; i++) {
            store.save(report("m" + i, "ann", "bob", null));
        }

        assertEquals(List.of("m5", "m4", "m3"),
                store.recentMatches(10).stream().map(MatchSummary::id).toList());
        assertEquals(5, store.ranking().getFirst().draws());
    }

    @Test
    void failureHalfwayThroughLeavesNoTrace() throws Exception {
        store.save(report("m1", "ann", "bob", Player.A));
        List<RankingEntry> before = store.ranking();
        // The match row and ann's rating are written before bob's update fails.
        execute("CREATE TRIGGER broken BEFORE UPDATE ON bots WHEN NEW.name = 'bob' "
                + "BEGIN SELECT RAISE(ABORT, 'disk on fire'); END");

        assertThrows(StorageException.class,
                () -> store.save(report("m2", "ann", "bob", Player.A)));
        assertEquals(before, store.ranking());
        assertTrue(store.findMatch("m2").isEmpty());

        execute("DROP TRIGGER broken");
        store.save(report("m2", "ann", "bob", Player.A));
        assertEquals(2, store.ranking().getFirst().wins());
    }

    @Test
    void savingTheSameMatchTwiceDoesNotCountTwice() {
        store.save(report("m1", "ann", "bob", Player.A));
        List<RankingEntry> before = store.ranking();

        assertThrows(StorageException.class,
                () -> store.save(report("m1", "ann", "bob", Player.A)));
        assertEquals(before, store.ranking());
    }

    @Test
    void parallelSavesLoseNothing() {
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 200; i++) {
                String id = "m" + i;
                Player winner = i % 2 == 0 ? Player.A : Player.B;
                threads.submit(() -> store.save(report(id, "ann", "bob", winner)));
            }
        }

        List<RankingEntry> ranking = store.ranking();
        assertEquals(2000, ranking.stream().mapToDouble(RankingEntry::rating).sum(), 1e-6);
        for (RankingEntry entry : ranking) {
            assertEquals(100, entry.wins());
            assertEquals(100, entry.losses());
        }
        assertEquals(200, store.recentMatches(1000).size());
    }

    private String file() {
        return folder.resolve("arena.db").toString();
    }

    private void execute(String sql) throws Exception {
        try (Connection other = DriverManager.getConnection("jdbc:sqlite:" + file());
                Statement statement = other.createStatement()) {
            statement.execute(sql);
        }
    }

    private static MatchReport report(String id, String botA, String botB, Player winner) {
        Random random = new Random(id.hashCode());
        Game game = new Game(BOARD);
        List<TurnMoves> moves = new ArrayList<>();
        while (!game.isFinished()) {
            Move a = Move.values()[random.nextInt(5)];
            Move b = Move.values()[random.nextInt(5)];
            game.play(a, b);
            moves.add(new TurnMoves(a, b));
        }
        return new MatchReport(id, botA, botB, BOARD, TIME,
                new MatchResult(winner, EndReason.TURNS_PLAYED, moves, game.state()));
    }
}
