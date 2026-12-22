package botsarena.server;

import botsarena.server.BotProtocol.BotMessage;
import botsarena.server.BotProtocol.Hello;
import botsarena.server.BotProtocol.MoveMessage;
import botsarena.server.BotProtocol.Pong;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsConfig;
import io.javalin.websocket.WsContext;
import io.javalin.websocket.WsMessageContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.List;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.WriteCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Turns WebSocket events into calls on the right bot. */
final class BotEndpoint {

    private static final Logger LOG = LoggerFactory.getLogger(BotEndpoint.class);
    private static final String BOT = "bot";
    private static final int POLICY_VIOLATION = 1008;

    private final ServerConfig config;
    private final BotRegistry registry;
    private final Matchmaker<ConnectedBot> matchmaker;

    BotEndpoint(ServerConfig config, BotRegistry registry,
            Matchmaker<ConnectedBot> matchmaker) {
        this.config = config;
        this.registry = registry;
        this.matchmaker = matchmaker;
    }

    void configure(WsConfig ws, Duration idleTimeout) {
        ws.onConnect(ctx -> ctx.session.setIdleTimeout(idleTimeout));
        ws.onMessage(this::onMessage);
        ws.onBinaryMessage(ctx -> onInvalid(ctx, "Binary messages are not supported"));
        ws.onClose(this::onClose);
    }

    private void onMessage(WsMessageContext ctx) {
        BotMessage message;
        try {
            message = BotProtocol.parse(ctx.message());
        } catch (ProtocolException e) {
            onInvalid(ctx, e.getMessage());
            return;
        }
        ConnectedBot bot = ctx.attribute(BOT);
        switch (message) {
            case Hello hello when bot == null -> join(ctx, hello);
            case MoveMessage move when bot != null ->
                    bot.session().onMove(move.matchId(), move.turn(), move.move());
            case Pong pong when bot != null -> bot.onPong();
            default -> onInvalid(ctx, "Unexpected message");
        }
    }

    private void join(WsContext ctx, Hello hello) {
        if (!isCorrectKey(hello.key())) {
            reject(ctx.session, "Wrong key");
            return;
        }
        ConnectedBot bot = new ConnectedBot(hello.name(), ctx.session, config.rules().turnLimit());
        if (!registry.add(bot)) {
            reject(ctx.session, "Name is already in use");
            return;
        }
        ctx.attribute(BOT, bot);
        LOG.info("Bot {} joined", bot.name());
        bot.send(BotProtocol.welcome(bot.name()));
        matchmaker.enter(List.of(bot));
    }

    private void onClose(WsCloseContext ctx) {
        ConnectedBot bot = ctx.attribute(BOT);
        if (bot != null) {
            bot.session().onDisconnect();
            matchmaker.leave(bot);
            registry.remove(bot);
            LOG.info("Bot {} left", bot.name());
        }
    }

    /** A known bot loses its turn; a stranger is disconnected. */
    private void onInvalid(WsContext ctx, String reason) {
        ConnectedBot bot = ctx.attribute(BOT);
        if (bot != null) {
            bot.session().onInvalidMessage();
        } else {
            reject(ctx.session, reason);
        }
    }

    private static void reject(Session socket, String reason) {
        socket.getRemote().sendString(BotProtocol.error(reason), new WriteCallback() {
            @Override
            public void writeSuccess() {
                socket.close(POLICY_VIOLATION, reason);
            }
        });
    }

    /** Compares in constant time, so response times do not help in guessing the key. */
    private boolean isCorrectKey(String key) {
        return MessageDigest.isEqual(
                key.getBytes(StandardCharsets.UTF_8),
                config.botKey().getBytes(StandardCharsets.UTF_8));
    }
}
