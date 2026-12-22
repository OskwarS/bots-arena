package botsarena.server;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class MatchmakerTest {

    private static final class FakeBot implements Contestant {
        final String name;
        volatile boolean connected = true;

        FakeBot(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public boolean isConnected() {
            return connected;
        }
    }

    private final List<List<FakeBot>> pairs = new ArrayList<>();
    private final Matchmaker<FakeBot> matchmaker =
            new Matchmaker<>((a, b) -> pairs.add(List.of(a, b)));
    private final FakeBot a = new FakeBot("a");
    private final FakeBot b = new FakeBot("b");
    private final FakeBot c = new FakeBot("c");

    @Test
    void waitsForASecondBot() {
        matchmaker.enter(List.of(a));
        assertTrue(pairs.isEmpty());

        matchmaker.enter(List.of(b));
        assertEquals(List.of(List.of(a, b)), pairs);
    }

    @Test
    void longestWaitingBotPlaysNextInsteadOfARematch() {
        matchmaker.enter(List.of(a));
        matchmaker.enter(List.of(b));
        matchmaker.enter(List.of(c));

        matchmaker.enter(List.of(a, b));

        assertEquals(List.of(c, a), pairs.get(1));
    }

    @Test
    void twoBotsMayPlayAgainWhenNobodyElseIsFree() {
        matchmaker.enter(List.of(a, b));
        matchmaker.enter(List.of(a, b));
        assertEquals(2, pairs.size());
    }

    @Test
    void botThatLeftIsNotPaired() {
        matchmaker.enter(List.of(a));
        a.connected = false;
        matchmaker.leave(a);

        matchmaker.enter(List.of(b, c));

        assertEquals(List.of(List.of(b, c)), pairs);
    }

    @Test
    void botThatDisconnectedDuringItsMatchDoesNotComeBack() {
        matchmaker.enter(List.of(a, b));
        a.connected = false;
        matchmaker.leave(a);

        matchmaker.enter(List.of(a, b));
        assertEquals(1, pairs.size());

        matchmaker.enter(List.of(c));
        assertEquals(List.of(b, c), pairs.get(1));
    }

    @Test
    void everyBotRegularlyMeetsEveryOther() {
        List<FakeBot> bots = bots(5);
        Random random = new Random(1);
        matchmaker.enter(bots);
        Map<Set<String>, Integer> meetings = new HashMap<>();
        List<List<FakeBot>> running = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            running.addAll(pairs);
            pairs.clear();
            List<FakeBot> finished = running.remove(random.nextInt(running.size()));
            meetings.merge(Set.of(finished.get(0).name, finished.get(1).name), 1, Integer::sum);
            matchmaker.enter(finished);
        }

        assertEquals(10, meetings.size(), "all possible pairs");
        assertTrue(meetings.values().stream().allMatch(count -> count >= 10), meetings.toString());
    }

    @Test
    void noBotPlaysTwoMatchesAtOnce() throws Exception {
        Set<FakeBot> playing = ConcurrentHashMap.newKeySet();
        Set<String> violations = ConcurrentHashMap.newKeySet();
        CountDownLatch matches = new CountDownLatch(2000);
        AtomicReference<Matchmaker<FakeBot>> shared = new AtomicReference<>();
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            shared.set(new Matchmaker<>((first, second) -> threads.submit(() -> {
                if (first == second || !playing.add(first) || !playing.add(second)) {
                    violations.add(first.name + " vs " + second.name);
                }
                Thread.sleep(0, ThreadLocalRandom.current().nextInt(100_000));
                playing.remove(first);
                playing.remove(second);
                matches.countDown();
                if (matches.getCount() > 0) {
                    shared.get().enter(List.of(first, second));
                }
                return null;
            })));
            for (FakeBot bot : bots(21)) {
                threads.submit(() -> shared.get().enter(List.of(bot)));
            }
            assertTrue(matches.await(15, TimeUnit.SECONDS), "left: " + matches.getCount());
        }
        assertEquals(Set.of(), violations);
    }

    private static List<FakeBot> bots(int count) {
        List<FakeBot> bots = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            bots.add(new FakeBot("bot" + i));
        }
        return bots;
    }
}
