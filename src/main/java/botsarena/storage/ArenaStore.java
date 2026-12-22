package botsarena.storage;

import botsarena.game.GameConfig;
import botsarena.game.GameState;
import botsarena.game.Player;
import botsarena.match.EndReason;
import botsarena.match.MatchResult;
import botsarena.server.MatchReport;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Saves matches and the ranking in an SQLite file.
 *
 * <p>SQLite allows one writer at a time anyway, so a single connection guarded by a lock is enough.
 * It is a ReentrantLock on purpose: in Java 21 a virtual thread waiting for {@code synchronized}
 * keeps its carrier thread busy, so matches queueing here to be saved stalled all other matches.
 */
public final class ArenaStore implements AutoCloseable {

    private static final String SUMMARY_COLUMNS =
            "id, bot_a, bot_b, winner, reason, score_a, score_b, turns, finished_at";

    private final ReentrantLock lock = new ReentrantLock();
    private final Connection connection;
    private final int matchesToKeep;

    /** @param matchesToKeep older matches are deleted, because the arena never stops playing */
    public ArenaStore(String file, int matchesToKeep) {
        this.matchesToKeep = matchesToKeep;
        try {
            connection = DriverManager.getConnection("jdbc:sqlite:" + file);
            createTables();
        } catch (SQLException e) {
            throw new StorageException("Cannot open the database " + file, e);
        }
    }

    private void createTables() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            // Write-ahead log: faster small writes and still safe when the process is killed.
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA busy_timeout = 5000");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS matches (
                        seq          INTEGER PRIMARY KEY AUTOINCREMENT,
                        id           TEXT    NOT NULL UNIQUE,
                        bot_a        TEXT    NOT NULL,
                        bot_b        TEXT    NOT NULL,
                        winner       TEXT    CHECK (winner IN ('A', 'B')),
                        reason       TEXT    NOT NULL,
                        score_a      INTEGER NOT NULL,
                        score_b      INTEGER NOT NULL,
                        turns        INTEGER NOT NULL,
                        finished_at  INTEGER NOT NULL,
                        board_width  INTEGER NOT NULL,
                        board_height INTEGER NOT NULL,
                        turn_limit   INTEGER NOT NULL,
                        moves        TEXT    NOT NULL
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS bots (
                        name   TEXT    PRIMARY KEY,
                        rating REAL    NOT NULL,
                        wins   INTEGER NOT NULL DEFAULT 0,
                        draws  INTEGER NOT NULL DEFAULT 0,
                        losses INTEGER NOT NULL DEFAULT 0
                    )""");
        }
    }

    /** Saves the match and both ratings in one transaction: either everything or nothing. */
    public void save(MatchReport report) {
        lock.lock();
        try {
            try {
                connection.setAutoCommit(false);
                try {
                    insertMatch(report);
                    updateRatings(report);
                    deleteOldMatches();
                    connection.commit();
                } catch (SQLException | RuntimeException e) {
                    connection.rollback();
                    throw e;
                } finally {
                    connection.setAutoCommit(true);
                }
            } catch (SQLException e) {
                throw new StorageException("Cannot save match " + report.matchId(), e);
            }
        } finally {
            lock.unlock();
        }
    }

    private void insertMatch(MatchReport report) throws SQLException {
        MatchResult result = report.result();
        GameState end = result.finalState();
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO matches (" + SUMMARY_COLUMNS
                        + ", board_width, board_height, turn_limit, moves)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            insert.setString(1, report.matchId());
            insert.setString(2, report.botA());
            insert.setString(3, report.botB());
            insert.setString(4, result.winner() == null ? null : result.winner().name());
            insert.setString(5, result.reason().name());
            insert.setInt(6, end.score(Player.A));
            insert.setInt(7, end.score(Player.B));
            insert.setInt(8, result.moves().size());
            insert.setLong(9, report.finishedAt().toEpochMilli());
            insert.setInt(10, report.game().width());
            insert.setInt(11, report.game().height());
            insert.setInt(12, report.game().turns());
            insert.setString(13, MoveCodec.encode(result.moves()));
            insert.executeUpdate();
        }
    }

    private void updateRatings(MatchReport report) throws SQLException {
        Player winner = report.result().winner();
        double scoreA = winner == null ? 0.5 : winner == Player.A ? 1 : 0;
        // Both ratings are read before either changes.
        double ratingA = rating(report.botA());
        double ratingB = rating(report.botB());
        updateBot(report.botA(), ratingA + Elo.gain(ratingA, ratingB, scoreA), scoreA);
        updateBot(report.botB(), ratingB + Elo.gain(ratingB, ratingA, 1 - scoreA), 1 - scoreA);
    }

    private double rating(String bot) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT rating FROM bots WHERE name = ?")) {
            select.setString(1, bot);
            try (ResultSet row = select.executeQuery()) {
                return row.next() ? row.getDouble(1) : Elo.INITIAL_RATING;
            }
        }
    }

    private void updateBot(String bot, double rating, double score) throws SQLException {
        try (PreparedStatement upsert = connection.prepareStatement("""
                INSERT INTO bots (name, rating, wins, draws, losses) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (name) DO UPDATE SET
                    rating = excluded.rating,
                    wins   = wins   + excluded.wins,
                    draws  = draws  + excluded.draws,
                    losses = losses + excluded.losses""")) {
            upsert.setString(1, bot);
            upsert.setDouble(2, rating);
            upsert.setInt(3, score == 1 ? 1 : 0);
            upsert.setInt(4, score == 0.5 ? 1 : 0);
            upsert.setInt(5, score == 0 ? 1 : 0);
            upsert.executeUpdate();
        }
    }

    private void deleteOldMatches() throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM matches WHERE seq <= (SELECT MAX(seq) FROM matches) - ?")) {
            delete.setInt(1, matchesToKeep);
            delete.executeUpdate();
        }
    }

    /** Returns all bots, the best first. */
    public List<RankingEntry> ranking() {
        lock.lock();
        try {
            try (Statement statement = connection.createStatement();
                    ResultSet row = statement.executeQuery("SELECT name, rating, wins, draws, losses"
                            + " FROM bots ORDER BY rating DESC, name")) {
                List<RankingEntry> ranking = new ArrayList<>();
                while (row.next()) {
                    ranking.add(new RankingEntry(row.getString("name"), row.getDouble("rating"),
                            row.getInt("wins"), row.getInt("draws"), row.getInt("losses")));
                }
                return ranking;
            } catch (SQLException e) {
                throw new StorageException("Cannot read the ranking", e);
            }
        } finally {
            lock.unlock();
        }
    }

    /** Returns the latest matches, the newest first. */
    public List<MatchSummary> recentMatches(int limit) {
        lock.lock();
        try {
            try (PreparedStatement select = connection.prepareStatement(
                    "SELECT " + SUMMARY_COLUMNS + " FROM matches ORDER BY seq DESC LIMIT ?")) {
                select.setInt(1, limit);
                try (ResultSet row = select.executeQuery()) {
                    List<MatchSummary> matches = new ArrayList<>();
                    while (row.next()) {
                        matches.add(readSummary(row));
                    }
                    return matches;
                }
            } catch (SQLException e) {
                throw new StorageException("Cannot read recent matches", e);
            }
        } finally {
            lock.unlock();
        }
    }

    public Optional<SavedMatch> findMatch(String id) {
        lock.lock();
        try {
            try (PreparedStatement select = connection.prepareStatement(
                    "SELECT * FROM matches WHERE id = ?")) {
                select.setString(1, id);
                try (ResultSet row = select.executeQuery()) {
                    if (!row.next()) {
                        return Optional.empty();
                    }
                    GameConfig game = new GameConfig(row.getInt("board_width"),
                            row.getInt("board_height"), row.getInt("turn_limit"));
                    return Optional.of(new SavedMatch(
                            readSummary(row), game, MoveCodec.decode(row.getString("moves"))));
                }
            } catch (SQLException e) {
                throw new StorageException("Cannot read match " + id, e);
            }
        } finally {
            lock.unlock();
        }
    }

    private static MatchSummary readSummary(ResultSet row) throws SQLException {
        String winner = row.getString("winner");
        return new MatchSummary(
                row.getString("id"), row.getString("bot_a"), row.getString("bot_b"),
                winner == null ? null : Player.valueOf(winner),
                EndReason.valueOf(row.getString("reason")),
                row.getInt("score_a"), row.getInt("score_b"), row.getInt("turns"),
                Instant.ofEpochMilli(row.getLong("finished_at")));
    }

    @Override
    public void close() {
        lock.lock();
        try {
            try {
                connection.close();
            } catch (SQLException e) {
                throw new StorageException("Cannot close the database", e);
            }
        } finally {
            lock.unlock();
        }
    }
}
