package botsarena.web;

import static org.junit.jupiter.api.Assertions.*;

import botsarena.game.Game;
import botsarena.game.GameConfig;
import botsarena.game.Move;
import botsarena.game.Player;
import botsarena.match.EndReason;
import botsarena.match.MatchResult;
import botsarena.match.MatchRules;
import botsarena.match.TurnMoves;
import botsarena.server.ArenaServer;
import botsarena.server.MatchReport;
import botsarena.server.ServerConfig;
import botsarena.storage.ArenaStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApiRoutesTest {

    private static final GameConfig BOARD = new GameConfig(3, 1, 2);

    @TempDir
    Path folder;
    private ArenaStore store;
    private ArenaServer server;

    @BeforeEach
    void start() {
        store = new ArenaStore(folder.resolve("arena.db").toString(), 100);
        ServerConfig config = new ServerConfig(0, "key", MatchRules.STANDARD,
                Duration.ofSeconds(60), Duration.ZERO, Duration.ZERO);
        server = new ArenaServer(config, store::save, new ApiRoutes(store)::register);
        server.start();

        Game game = new Game(BOARD);
        game.play(Move.RIGHT, Move.STAY);
        store.save(new MatchReport("m1", "ann", "bob", BOARD, Instant.ofEpochMilli(1234),
                new MatchResult(Player.A, EndReason.DISCONNECTED,
                        List.of(new TurnMoves(Move.RIGHT, Move.STAY)), game.state())));
    }

    @AfterEach
    void stop() {
        server.close();
        store.close();
    }

    @Test
    void ranking() throws Exception {
        JsonNode best = json("/api/ranking").path(0);
        assertEquals("ann", best.path("name").asText());
        assertEquals(1016, best.path("rating").asInt());
        assertEquals(1, best.path("wins").asInt());
    }

    @Test
    void recentMatches() throws Exception {
        JsonNode match = json("/api/matches").path(0);
        assertEquals("m1", match.path("id").asText());
        assertEquals("A", match.path("winner").asText());
        assertEquals("DISCONNECTED", match.path("reason").asText());
        assertEquals(2, match.path("scoreA").asInt());
        assertEquals(1234, match.path("finishedAt").asLong());
    }

    @Test
    void replayContainsEveryTurn() throws Exception {
        JsonNode replay = json("/api/matches/m1");
        assertEquals("ann", replay.path("match").path("botA").asText());
        assertEquals(2, replay.path("frames").size());
        assertEquals("A.B", replay.path("frames").path(0).path("rows").path(0).asText());
        assertEquals("AAB", replay.path("frames").path(1).path("rows").path(0).asText());
        assertEquals(1, replay.path("frames").path(1).path("positionA").path("x").asInt());
        assertEquals(2, replay.path("frames").path(1).path("scoreA").asInt());
    }

    @Test
    void unknownMatchIsNotFound() throws Exception {
        assertEquals(404, get("/api/matches/nope").statusCode());
    }

    @Test
    void servesThePageAndForbidsForeignScripts() throws Exception {
        HttpResponse<String> page = get("/");
        assertEquals(200, page.statusCode());
        assertTrue(page.body().contains("BotsArena"));
        assertTrue(page.headers().firstValue("Content-Security-Policy").orElse("")
                .contains("default-src 'self'"));
    }

    private JsonNode json(String path) throws Exception {
        HttpResponse<String> response = get(path);
        assertEquals(200, response.statusCode(), response.body());
        return new ObjectMapper().readTree(response.body());
    }

    private HttpResponse<String> get(String path) throws Exception {
        URI uri = URI.create("http://localhost:" + server.port() + path);
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(HttpRequest.newBuilder(uri).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }
}
