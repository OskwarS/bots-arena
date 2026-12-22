package botsarena.match;

import botsarena.game.Move;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Pairs questions sent to a bot with the answers that come back.
 *
 * <p>The match thread calls {@link #requestMove}, the network thread calls the {@code on...}
 * methods. They meet only in the pending question, so no locks are needed.
 */
public final class BotSession implements BotConnection {

    private record Pending(TurnRequest request, CompletableFuture<Move> answer) {
    }

    private final String name;
    private final Consumer<TurnRequest> sender;
    private final AtomicReference<Pending> pending = new AtomicReference<>();
    private volatile boolean disconnected;

    /** @param sender delivers a question to the bot; must not block, or it would stall the match */
    public BotSession(String name, Consumer<TurnRequest> sender) {
        this.name = name;
        this.sender = sender;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public CompletableFuture<Move> requestMove(TurnRequest request) {
        CompletableFuture<Move> answer = new CompletableFuture<>();
        pending.set(new Pending(request, answer));
        // Checked after publishing the question: a disconnection happening right now
        // is noticed either here or by onDisconnect, never by neither.
        if (disconnected) {
            answer.completeExceptionally(new BotDisconnectedException(name));
            return answer;
        }
        try {
            sender.accept(request);
        } catch (RuntimeException e) {
            onDisconnect();
        }
        return answer;
    }

    public boolean isConnected() {
        return !disconnected;
    }

    /** Accepts a move only if it answers the current question; anything else is stale. */
    public void onMove(String matchId, int turn, Move move) {
        Pending current = pending.get();
        if (current != null
                && current.request().matchId().equals(matchId)
                && current.request().turn() == turn) {
            current.answer().complete(move);
        }
    }

    public void onInvalidMessage() {
        failPending(new InvalidMoveException(name));
    }

    public void onDisconnect() {
        disconnected = true;
        failPending(new BotDisconnectedException(name));
    }

    private void failPending(RuntimeException reason) {
        Pending current = pending.get();
        if (current != null) {
            current.answer().completeExceptionally(reason);
        }
    }
}
