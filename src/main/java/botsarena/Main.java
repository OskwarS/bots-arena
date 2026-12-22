package botsarena;

import botsarena.bots.BotClient;
import botsarena.bots.GreedyStrategy;
import botsarena.bots.RandomStrategy;
import botsarena.bots.Strategy;
import botsarena.match.MatchRules;
import botsarena.server.ArenaServer;
import botsarena.server.ServerConfig;
import java.net.URI;
import java.time.Duration;

public final class Main {

    private static final String USAGE = """
            Usage:
              server                 start the arena
              bot <strategy> <name>  connect a bot; strategies: greedy, random
            Environment: BOT_KEY (required), PORT (7070), ARENA_URL (ws://localhost:7070/bot)""";

    private Main() {
    }

    public static void main(String[] args) {
        try {
            if (args.length == 1 && args[0].equals("server")) {
                startServer();
            } else if (args.length == 3 && args[0].equals("bot")) {
                runBot(strategy(args[1]), args[2]);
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
        ServerConfig config = new ServerConfig(
                port, System.getenv("BOT_KEY"), MatchRules.STANDARD, Duration.ofSeconds(10));
        ArenaServer server = new ArenaServer(config, report -> { });
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));
        server.start();
    }

    private static void runBot(Strategy strategy, String name) {
        URI uri = URI.create(env("ARENA_URL", "ws://localhost:7070/bot"));
        new BotClient(uri, name, env("BOT_KEY", ""), strategy).run();
    }

    private static Strategy strategy(String name) {
        return switch (name) {
            case "greedy" -> new GreedyStrategy();
            case "random" -> new RandomStrategy();
            default -> throw new IllegalArgumentException("Unknown strategy: " + name);
        };
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
