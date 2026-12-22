package botsarena.bench;

import botsarena.game.Move;
import botsarena.match.EndReason;
import botsarena.match.MatchRules;
import botsarena.match.TurnMoves;
import botsarena.server.ArenaServer;
import botsarena.server.MatchReport;
import botsarena.server.ServerConfig;
import botsarena.storage.ArenaStore;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.LongAdder;

/**
 * Measures how many matches the server can run at once with the standard rules.
 *
 * <p>The server runs in this process and the bots in a second one. They never choose STAY, so
 * every STAY in a result is a turn that did not fit in the time limit. Run it with:
 * {@code java -cp target/bots-arena.jar botsarena.bench.LoadTest <matches> <seconds>}
 */
public final class LoadTest {

    static final String KEY = "load-test";

    private final LongAdder matches = new LongAdder();
    private final LongAdder forfeits = new LongAdder();
    private final LongAdder moves = new LongAdder();
    private final LongAdder missed = new LongAdder();

    private LoadTest() {
    }

    public static void main(String[] args) throws Exception {
        new LoadTest().run(Integer.parseInt(args[0]), Integer.parseInt(args[1]));
    }

    private void run(int parallelMatches, int seconds) throws Exception {
        Path folder = Files.createTempDirectory("load-test");
        ArenaStore store = new ArenaStore(folder.resolve("arena.db").toString(), 1000);
        ServerConfig config = new ServerConfig(0, KEY, MatchRules.STANDARD,
                Duration.ofSeconds(10), Duration.ofSeconds(1), Duration.ofSeconds(1));
        ArenaServer server = new ArenaServer(config, report -> {
            store.save(report);
            count(report);
        }, app -> { });
        server.start();

        long start = System.nanoTime();
        Process bots = new ProcessBuilder(
                ProcessHandle.current().info().command().orElse("java"),
                "-cp", System.getProperty("java.class.path"), LoadBots.class.getName(),
                String.valueOf(server.port()), String.valueOf(2 * parallelMatches),
                String.valueOf(seconds)).inheritIO().start();
        int exitCode = bots.waitFor();
        double elapsed = (System.nanoTime() - start) / 1e9;
        printSummary(parallelMatches, elapsed);
        System.exit(exitCode);
    }

    private void count(MatchReport report) {
        if (report.result().reason() == EndReason.DISCONNECTED) {
            return; // The bots leave when the time is up, cutting off the last matches.
        }
        matches.increment();
        if (report.result().reason() == EndReason.MISSED_TURNS) {
            forfeits.increment();
        }
        for (TurnMoves turn : report.result().moves()) {
            moves.add(2);
            missed.add((turn.a() == Move.STAY ? 1 : 0) + (turn.b() == Move.STAY ? 1 : 0));
        }
    }

    private void printSummary(int parallelMatches, double elapsed) throws Exception {
        Runtime runtime = Runtime.getRuntime();
        long cpuNanos = ((com.sun.management.OperatingSystemMXBean)
                ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime();
        System.out.printf("SERVER %d parallel: finished %d, forfeits %d, missed %d of %d moves"
                        + " (%.3f%%), CPU %.1f cores, heap %d MB, platform threads %d%n",
                parallelMatches, matches.sum(), forfeits.sum(), missed.sum(), moves.sum(),
                100.0 * missed.sum() / Math.max(1, moves.sum()), cpuNanos / 1e9 / elapsed,
                (runtime.totalMemory() - runtime.freeMemory()) >> 20,
                ManagementFactory.getThreadMXBean().getPeakThreadCount());
    }
}
