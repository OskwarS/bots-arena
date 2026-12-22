package botsarena.server;

import static org.junit.jupiter.api.Assertions.*;

import botsarena.game.Game;
import botsarena.game.GameConfig;
import botsarena.game.Move;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class LiveFeedTest {

    private final LiveFeed feed = new LiveFeed(2);
    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();

    @Test
    void newViewerSeesTheCurrentStateAtOnce() throws Exception {
        feed.update(match("m1", 3));
        feed.addViewer("v", received::add);

        JsonNode shown = next().path("matches").path(0);
        assertEquals("m1", shown.path("id").asText());
        assertEquals(3, shown.path("turn").asInt());
        assertEquals(5, shown.path("rows").size());
    }

    @Test
    void unchangedStateIsNotSentAgain() throws Exception {
        feed.addViewer("v", received::add);
        next();
        feed.update(match("m1", 1));
        feed.publish();
        feed.publish();
        feed.publish();

        assertEquals(1, next().path("matches").size());
        assertNull(received.poll(100, TimeUnit.MILLISECONDS));
    }

    @Test
    void finishedMatchDisappearsAfterRemoval() throws Exception {
        feed.update(match("m1", 1));
        feed.addViewer("v", received::add);
        next();
        feed.remove("m1");
        feed.publish();

        assertEquals(0, next().path("matches").size());
    }

    @Test
    void blockedViewerDelaysNobodyAndLaterGetsTheNewestState() throws Exception {
        CountDownLatch unblock = new CountDownLatch(1);
        BlockingQueue<String> slow = new LinkedBlockingQueue<>();
        feed.addViewer("slow", frame -> {
            try {
                unblock.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            slow.add(frame);
        });
        feed.addViewer("fast", received::add);
        next();

        for (int turn = 1; turn <= 90; turn++) {
            feed.update(match("m1", turn));
            feed.publish();
            assertEquals(turn, next().path("matches").path(0).path("turn").asInt());
        }
        unblock.countDown();

        int last = 0;
        int frames = 0;
        while (last != 90) {
            String frame = slow.poll(5, TimeUnit.SECONDS);
            assertNotNull(frame, "the newest state never arrived");
            last = new ObjectMapper().readTree(frame).path("matches").path(0).path("turn").asInt();
            frames++;
        }
        assertTrue(frames <= 12, "old frames must be dropped, got " + frames);
    }

    @Test
    void refusesViewersOverTheLimit() {
        assertTrue(feed.addViewer("1", frame -> { }));
        assertTrue(feed.addViewer("2", frame -> { }));
        assertFalse(feed.addViewer("3", frame -> { }));

        feed.removeViewer("1");
        assertTrue(feed.addViewer("3", frame -> { }));
    }

    private JsonNode next() throws Exception {
        String frame = received.poll(5, TimeUnit.SECONDS);
        assertNotNull(frame, "no frame");
        return new ObjectMapper().readTree(frame);
    }

    private static LiveMatch match(String id, int turns) {
        Game game = new Game(new GameConfig(5, 5, 100));
        for (int i = 0; i < turns; i++) {
            game.play(Move.RIGHT, Move.STAY);
        }
        return new LiveMatch(id, "ann", "bob", game.state(), 0, 0, null);
    }
}
