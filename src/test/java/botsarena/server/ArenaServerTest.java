package botsarena.server;

import static org.junit.jupiter.api.Assertions.*;

import botsarena.bots.BotClient;
import botsarena.bots.GreedyStrategy;
import botsarena.bots.RandomStrategy;
import botsarena.bots.Strategy;
import botsarena.game.GameConfig;
import botsarena.game.Player;
import botsarena.match.EndReason;
import botsarena.match.MatchRules;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class ArenaServerTest {

    private static final MatchRules RULES =
            new MatchRules(new GameConfig(5, 5, 30), Duration.ofSeconds(5), 5, Duration.ZERO);

    private final BlockingQueue<MatchReport> reports = new LinkedBlockingQueue<>();
    private ArenaServer server;

    @BeforeEach
    void start() {
        server = new ArenaServer(config(Duration.ofSeconds(60)), reports::add, app -> { });
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void twoRealBotsPlayAWholeMatch() throws Exception {
        startBot("greedy", new GreedyStrategy());
        startBot("random", new RandomStrategy());

        MatchReport report = nextReport();
        assertEquals(Set.of("greedy", "random"), Set.of(report.botA(), report.botB()));
        assertEquals(EndReason.TURNS_PLAYED, report.result().reason());
        assertEquals(30, report.result().moves().size());
    }

    @Test
    void droppedConnectionForfeitsTheMatch() throws Exception {
        RawClient a = RawClient.joined(server.port(), "a");
        RawClient b = RawClient.joined(server.port(), "b");
        a.expect("turn");
        JsonNode turn = b.expect("turn");
        a.disconnect();
        b.send(stay(turn));

        MatchReport report = nextReport();
        assertEquals(EndReason.DISCONNECTED, report.result().reason());
        assertEquals("b", winnerOf(report));
        JsonNode end = b.expect("end");
        assertEquals("WIN", end.path("result").asText());
        assertEquals("DISCONNECTED", end.path("reason").asText());
    }

    @Test
    void garbageDuringAMatchLeadsToAForfeit() throws Exception {
        RawClient bad = RawClient.joined(server.port(), "bad");
        RawClient good = RawClient.joined(server.port(), "good");
        for (int i = 0; i < 5; i++) {
            bad.expect("turn");
            bad.send("garbage");
            good.send(stay(good.expect("turn")));
        }

        MatchReport report = nextReport();
        assertEquals(EndReason.MISSED_TURNS, report.result().reason());
        assertEquals("good", winnerOf(report));
        assertEquals("LOSS", bad.expect("end").path("result").asText());
    }

    @Test
    void tooLongMessageDisconnectsTheBot() throws Exception {
        RawClient bad = RawClient.joined(server.port(), "bad");
        RawClient good = RawClient.joined(server.port(), "good");
        bad.expect("turn");
        bad.send("x".repeat(5000));
        good.send(stay(good.expect("turn")));

        assertEquals(EndReason.DISCONNECTED, nextReport().result().reason());
    }

    @Test
    void wrongKeyIsRejected() throws Exception {
        RawClient client = new RawClient(server.port());
        client.hello("intruder", "wrong");

        client.expect("error");
        assertEquals(1008, client.closeCode());
    }

    @Test
    void garbageBeforeHelloIsRejected() throws Exception {
        RawClient client = new RawClient(server.port());
        client.send("garbage");

        client.expect("error");
        assertEquals(1008, client.closeCode());
    }

    @Test
    void moveBeforeHelloIsRejected() throws Exception {
        RawClient client = new RawClient(server.port());
        client.send("{\"type\":\"move\",\"matchId\":\"m\",\"turn\":0,\"move\":\"UP\"}");

        client.expect("error");
        assertEquals(1008, client.closeCode());
    }

    @Test
    void nameInUseIsRejectedAndTheFirstBotStaysConnected() throws Exception {
        RawClient first = RawClient.joined(server.port(), "same");
        RawClient second = new RawClient(server.port());
        second.hello("same", RawClient.KEY);
        second.expect("error");
        assertEquals(1008, second.closeCode());

        RawClient.joined(server.port(), "other");
        first.expect("turn");
    }

    @Test
    void botThatLeftWhileWaitingIsNotPairedAndFreesItsName() throws Exception {
        RawClient.joined(server.port(), "gone").disconnect();
        joinedOnceNameIsFree(server.port(), "gone").disconnect();
        RawClient back = joinedOnceNameIsFree(server.port(), "gone");
        RawClient other = RawClient.joined(server.port(), "other");

        back.send(stay(back.expect("turn")));
        other.send(stay(other.expect("turn")));
        back.expect("turn");
        assertTrue(reports.isEmpty(), "no match may be lost to the connections that left");
    }

    @Test
    void serverRefusesToRunWithoutAKey() {
        assertThrows(IllegalArgumentException.class, () -> new ServerConfig(0, " ", RULES, Duration.ofSeconds(1), Duration.ZERO, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new ServerConfig(0, null, RULES, Duration.ofSeconds(1), Duration.ZERO, Duration.ZERO));
    }

    @Test
    void frozenBotIsDisconnectedWhileARespondingOneStays() throws Exception {
        try (ArenaServer pinging = new ArenaServer(config(Duration.ofMillis(200)), reports::add, app -> { })) {
            pinging.start();
            RawClient responding = RawClient.joined(pinging.port(), "responding");
            for (int i = 0; i < 5; i++) {
                responding.expect("ping");
                responding.send("{\"type\":\"pong\"}");
            }
            responding.disconnect();

            RawClient frozen = joinedOnceNameIsFree(pinging.port(), "frozen");
            frozen.expect("ping");
            // Never answers, so the server must drop it and release the name.
            joinedOnceNameIsFree(pinging.port(), "frozen");
        }
    }

    @Test
    void botsKeepPlayingOneMatchAfterAnother() throws Exception {
        startBot("greedy", new GreedyStrategy());
        startBot("random", new RandomStrategy());

        Set<String> matchIds = Set.of(
                nextReport().matchId(), nextReport().matchId(), nextReport().matchId());
        assertEquals(3, matchIds.size());
    }

    @Test
    void hungBotDoesNotDelayAParallelMatch() throws Exception {
        MatchRules rules = new MatchRules(new GameConfig(5, 5, 30), Duration.ofMillis(500), 5, Duration.ZERO);
        ServerConfig config = new ServerConfig(
                0, RawClient.KEY, rules, Duration.ofSeconds(60), Duration.ZERO, Duration.ofSeconds(60));
        try (ArenaServer arena = new ArenaServer(config, reports::add, app -> { })) {
            arena.start();
            RawClient.joined(arena.port(), "hung1");
            RawClient.joined(arena.port(), "hung2").expect("turn");
            startBot(arena.port(), "greedy", new GreedyStrategy());
            startBot(arena.port(), "random", new RandomStrategy());

            MatchReport first = nextReport();
            MatchReport second = nextReport();
            assertEquals(Set.of("greedy", "random"), Set.of(first.botA(), first.botB()));
            assertEquals(EndReason.TURNS_PLAYED, first.result().reason());
            assertEquals(Set.of("hung1", "hung2"), Set.of(second.botA(), second.botB()));
            assertEquals(EndReason.MISSED_TURNS, second.result().reason());
        }
    }

    @Test
    void botThatLeftDuringAMatchIsNotPairedAgain() throws Exception {
        RawClient leaving = RawClient.joined(server.port(), "leaving");
        RawClient staying = RawClient.joined(server.port(), "staying");
        leaving.disconnect();
        staying.send(stay(staying.expect("turn")));
        assertEquals("staying", winnerOf(nextReport()));
        staying.expect("end");

        startBot("greedy", new GreedyStrategy());
        staying.expect("turn");
        staying.disconnect();
        MatchReport next = nextReport();
        assertEquals(Set.of("staying", "greedy"), Set.of(next.botA(), next.botB()));
    }

    @Test
    void viewersWatchMatchesLive() throws Exception {
        RawClient viewer = new RawClient(server.port(), "/live");
        assertEquals(0, viewer.expect("live").path("matches").size());

        RawClient.joined(server.port(), "ann");
        RawClient.joined(server.port(), "bob").expect("turn");

        JsonNode match = viewer.expect("live").path("matches").path(0);
        assertEquals("ann", match.path("botA").asText());
        assertEquals("bob", match.path("botB").asText());
        assertEquals(1, match.path("scoreA").asInt());
        assertEquals(0, match.path("turn").asInt(), "viewers must see the starting positions");
        assertEquals(0, match.path("positionA").path("x").asInt());
    }

    private static ServerConfig config(Duration pingInterval) {
        return new ServerConfig(0, RawClient.KEY, RULES, pingInterval,
                Duration.ofMillis(150), Duration.ofMillis(10));
    }

    private void startBot(String name, Strategy strategy) {
        startBot(server.port(), name, strategy);
    }

    private static void startBot(int port, String name, Strategy strategy) {
        URI uri = URI.create("ws://localhost:" + port + "/bot");
        Thread.startVirtualThread(() -> new BotClient(uri, name, RawClient.KEY, strategy).run());
    }

    private static RawClient joinedOnceNameIsFree(int port, String name) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            RawClient client = new RawClient(port);
            client.hello(name, RawClient.KEY);
            try {
                client.expect("welcome");
                return client;
            } catch (AssertionError stillTaken) {
                Thread.sleep(20);
            }
        }
        throw new AssertionError("Name was never released: " + name);
    }

    private MatchReport nextReport() throws InterruptedException {
        MatchReport report = reports.poll(10, TimeUnit.SECONDS);
        assertNotNull(report, "match did not finish");
        return report;
    }

    private static String winnerOf(MatchReport report) {
        return report.result().winner() == Player.A ? report.botA() : report.botB();
    }

    private static String stay(JsonNode turn) {
        return "{\"type\":\"move\",\"matchId\":\"%s\",\"turn\":%d,\"move\":\"STAY\"}"
                .formatted(turn.path("matchId").asText(), turn.path("turn").asInt());
    }
}
