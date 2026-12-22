package botsarena.server;

import botsarena.game.Game;
import botsarena.game.Player;
import botsarena.match.MatchResult;
import botsarena.match.MatchRunner;
import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import io.javalin.websocket.WsConfig;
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
    private static final int MAX_VIEWERS = 200;
    private static final Duration FRAME_INTERVAL = Duration.ofMillis(50);
    private static final Duration IDLE_TIMEOUT = Duration.ofSeconds(30);

    private final ServerConfig config;
    private final Consumer<MatchReport> onMatchFinished;
    private final BotRegistry registry = new BotRegistry();
    private final Matchmaker<ConnectedBot> matchmaker;
    private final ExecutorService matches = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final LiveFeed live = new LiveFeed(MAX_VIEWERS);
    private final Javalin app;

    /** @param routes adds more HTTP endpoints to the same server */
    public ArenaServer(ServerConfig config, Consumer<MatchReport> onMatchFinished,
            Consumer<Javalin> routes) {
        this.config = config;
        this.onMatchFinished = onMatchFinished;
        this.matchmaker = new Matchmaker<>((a, b) -> matches.submit(() -> playAndReturn(a, b)));
        BotEndpoint endpoint = new BotEndpoint(config, registry, matchmaker);
        this.app = Javalin.create(javalin -> {
            javalin.showJavalinBanner = false;
            javalin.staticFiles.add("/public", Location.CLASSPATH);
            javalin.jetty.modifyWebSocketServletFactory(
                    factory -> factory.setMaxTextMessageSize(MAX_MESSAGE_BYTES));
        });
        app.before(ctx -> ctx.header("Content-Security-Policy",
                "default-src 'self'; connect-src 'self' ws: wss:"));
        app.ws("/bot", ws -> endpoint.configure(ws, IDLE_TIMEOUT));
        app.ws("/live", this::configureViewers);
        routes.accept(app);
    }

    public void start() {
        app.start(config.port());
        long interval = config.pingInterval().toMillis();
        timer.scheduleAtFixedRate(this::pingAll, interval, interval, TimeUnit.MILLISECONDS);
        long frame = FRAME_INTERVAL.toMillis();
        timer.scheduleAtFixedRate(live::publish, frame, frame, TimeUnit.MILLISECONDS);
    }

    public int port() {
        return app.port();
    }

    @Override
    public void close() {
        timer.shutdownNow();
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

    private void configureViewers(WsConfig ws) {
        ws.onConnect(ctx -> {
            // This send() blocks, which is fine here: it runs on the viewer's own thread.
            if (!live.addViewer(ctx.sessionId(), ctx::send)) {
                ctx.closeSession(1013, "Too many viewers");
            }
        });
        ws.onClose(ctx -> live.removeViewer(ctx.sessionId()));
    }

    private void playAndReturn(ConnectedBot botA, ConnectedBot botB) {
        String matchId = UUID.randomUUID().toString();
        try {
            play(matchId, botA, botB);
            Thread.sleep(config.matchBreak());
            live.remove(matchId);
            matchmaker.enter(List.of(botA, botB));
        } catch (InterruptedException e) {
            LOG.info("Match {} interrupted by server shutdown", matchId);
        }
    }

    private void play(String matchId, ConnectedBot botA, ConnectedBot botB)
            throws InterruptedException {
        try {
            LOG.info("Match {} started: {} vs {}", matchId, botA.name(), botB.name());
            live.update(new LiveMatch(matchId, botA.name(), botB.name(),
                    new Game(config.rules().game()).state(), 0, 0, null));
            Thread.sleep(config.startDelay());
            MatchResult result = new MatchRunner(
                    matchId, config.rules(), botA.session(), botB.session(),
                    (state, missedA, missedB) -> live.update(new LiveMatch(matchId,
                            botA.name(), botB.name(), state, missedA, missedB, null))).run();
            live.update(new LiveMatch(matchId, botA.name(), botB.name(),
                    result.finalState(), 0, 0, result));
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
