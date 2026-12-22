package botsarena;

import botsarena.bots.BotClient;
import botsarena.bots.Strategies;
import botsarena.bots.Strategy;
import botsarena.match.MatchRules;
import botsarena.server.ArenaServer;
import botsarena.server.ServerConfig;
import botsarena.storage.ArenaStore;
import botsarena.web.ApiRoutes;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Main {

    private static final Logger LOG = LoggerFactory.getLogger(Main.class);
    private static final int MATCHES_TO_KEEP = 1000;
    private static final Duration RECONNECT_DELAY = Duration.ofSeconds(3);
    private static final String USAGE = """
            Usage:
              server                 start the arena
              bot <strategy> <name>  connect one bot
              bots                   connect one bot of every strategy
              demo                   start the arena and, as a second process, all the bots
            Strategies: %s
            Environment: BOT_KEY (required), PORT (7070), DB_PATH (arena.db),
                         ARENA_URL (ws://localhost:7070/bot)"""
            .formatted(Strategies.NAMES);

    private Main() {
    }

    public static void main(String[] args) throws InterruptedException {
        try {
            if (args.length == 1 && args[0].equals("server")) {
                startServer();
            } else if (args.length == 1 && args[0].equals("bots")) {
                runAllBots();
            } else if (args.length == 1 && args[0].equals("demo")) {
                startServer();
                startBotsProcess();
            } else if (args.length == 3 && args[0].equals("bot")) {
                keepPlaying(Strategies.byName(args[1]), args[2]);
            } else {
                throw new IllegalArgumentException(USAGE);
            }
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    private static void startServer() {
        int port = Integer.parseInt(env("PORT", "7070"));
        ServerConfig config = new ServerConfig(port, System.getenv("BOT_KEY"),
                MatchRules.STANDARD, Duration.ofSeconds(10),
                Duration.ofSeconds(1), Duration.ofSeconds(3));
        ArenaStore store = new ArenaStore(env("DB_PATH", "arena.db"), MATCHES_TO_KEEP);
        ArenaServer server = new ArenaServer(config, store::save, new ApiRoutes(store)::register);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.close();
            store.close();
        }));
        server.start();
    }

    /**
     * For hosting that offers a single container. The bots are still a process of their own, so
     * a faulty one cannot damage the server. If they crash, the server exits and gets restarted.
     */
    private static void startBotsProcess() {
        ProcessBuilder command = new ProcessBuilder(
                ProcessHandle.current().info().command().orElse("java"), "-Xmx64m",
                "-XX:+UseSerialGC", "-cp", System.getProperty("java.class.path"),
                Main.class.getName(), "bots");
        command.environment().put("ARENA_URL", "ws://localhost:" + env("PORT", "7070") + "/bot");
        try {
            Process bots = command.inheritIO().start();
            Runtime.getRuntime().addShutdownHook(new Thread(bots::destroy));
            bots.onExit().thenRun(() -> System.exit(1));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot start the bots", e);
        }
    }

    private static void runAllBots() {
        for (String name : Strategies.NAMES) {
            Thread.ofPlatform().name(name).start(() -> {
                try {
                    keepPlaying(Strategies.byName(name), name);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
    }

    /** Reconnects forever, so bots survive a restart of the server. */
    private static void keepPlaying(Strategy strategy, String name) throws InterruptedException {
        URI uri = URI.create(env("ARENA_URL", "ws://localhost:7070/bot"));
        String key = env("BOT_KEY", "");
        while (true) {
            try {
                new BotClient(uri, name, key, strategy).run();
            } catch (RuntimeException e) {
                LOG.warn("{}: cannot connect: {}", name, e.getMessage());
            }
            Thread.sleep(RECONNECT_DELAY);
        }
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
