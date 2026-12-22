package botsarena.server;

import botsarena.game.Player;
import botsarena.match.MatchResult;
import botsarena.match.MatchRunner;
import io.javalin.Javalin;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Accepts bots and runs matches, each on its own virtual thread. */
public final class ArenaServer implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(ArenaServer.class);
    private static final int MAX_MESSAGE_BYTES = 4096;
    private static final Duration IDLE_TIMEOUT = Duration.ofSeconds(30);

    private final ServerConfig config;
    private final Consumer<MatchReport> onMatchFinished;
    private final BotRegistry registry = new BotRegistry();
    private final Matchmaker<ConnectedBot> matchmaker;
    private final ExecutorService matches = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService pinger = Executors.newSingleThreadScheduledExecutor();
    private final Javalin app;

    public ArenaServer(ServerConfig config, Consumer<MatchReport> onMatchFinished) {
        this.config = config;
        this.onMatchFinished = onMatchFinished;
        this.matchmaker = new Matchmaker<>((a, b) -> matches.submit(() -> playAndReturn(a, b)));
        BotEndpoint endpoint = new BotEndpoint(config, registry, matchmaker);
        this.app = Javalin.create(javalin -> {
            javalin.showJavalinBanner = false;
            javalin.jetty.modifyWebSocketServletFactory(
                    factory -> factory.setMaxTextMessageSize(MAX_MESSAGE_BYTES));
        });
        app.ws("/bot", ws -> endpoint.configure(ws, IDLE_TIMEOUT));
    }

    public void start() {
        app.start(config.port());
        long interval = config.pingInterval().toMillis();
        pinger.scheduleAtFixedRate(this::pingAll, interval, interval, TimeUnit.MILLISECONDS);
    }

    public int port() {
        return app.port();
    }

    @Override
    public void close() {
        pinger.shutdownNow();
        stopMatches();
        app.stop();
    }

    /** Interrupted matches are abandoned; a result being saved right now gets time to finish. */
    private void stopMatches() {
        matches.shutdownNow();
        try {
            if (!matches.awaitTermination(3, TimeUnit.SECONDS)) {
                LOG.warn("Some matches did not stop in time");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void playAndReturn(ConnectedBot botA, ConnectedBot botB) {
        String matchId = UUID.randomUUID().toString();
        try {
            play(matchId, botA, botB);
            Thread.sleep(config.matchBreak());
            matchmaker.enter(List.of(botA, botB));
        } catch (InterruptedException e) {
            LOG.info("Match {} interrupted by server shutdown", matchId);
        }
    }

    private void play(String matchId, ConnectedBot botA, ConnectedBot botB)
            throws InterruptedException {
        try {
            LOG.info("Match {} started: {} vs {}", matchId, botA.name(), botB.name());
            MatchResult result = new MatchRunner(
                    matchId, config.rules(), botA.session(), botB.session()).run();
            LOG.info("Match {} finished: winner {}, {} after {} turns", matchId,
                    winnerName(result, botA, botB), result.reason(), result.moves().size());
            sendQuietly(botA, BotProtocol.end(matchId, Player.A, result));
            sendQuietly(botB, BotProtocol.end(matchId, Player.B, result));
            onMatchFinished.accept(new MatchReport(matchId, botA.name(), botB.name(),
                    config.rules().game(), Instant.now(), result));
        } catch (RuntimeException e) {
            // Caught here so that a failed match does not take its bots out of the game.
            LOG.error("Match {} failed", matchId, e);
        }
    }

    private static String winnerName(MatchResult result, ConnectedBot botA, ConnectedBot botB) {
        if (result.winner() == null) {
            return "none (draw)";
        }
        return result.winner() == Player.A ? botA.name() : botB.name();
    }

    /** The bot may be gone already, which must not affect the opponent or the result. */
    private static void sendQuietly(ConnectedBot bot, String text) {
        try {
            bot.send(text);
        } catch (RuntimeException e) {
            LOG.debug("Could not send to {}", bot.name(), e);
        }
    }

    private void pingAll() {
        for (ConnectedBot bot : registry.all()) {
            try {
                bot.ping();
            } catch (RuntimeException e) {
                // An exception escaping from here would cancel all future pings.
                LOG.debug("Could not ping {}", bot.name(), e);
            }
        }
    }
}
