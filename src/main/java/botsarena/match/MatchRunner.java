package botsarena.match;

import botsarena.game.Game;
import botsarena.game.GameState;
import botsarena.game.Move;
import botsarena.game.Player;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Plays one match from start to finish on the calling thread. That thread is the only one touching
 * the game, and no bot can hold it for longer than the turn limit.
 */
public final class MatchRunner {

    /** One bot's seat in the match, with its current run of missed turns. */
    private static final class Seat {
        final Player player;
        final BotConnection bot;
        int missedInARow;
        boolean disconnected;

        Seat(Player player, BotConnection bot) {
            this.player = player;
            this.bot = bot;
        }
    }

    private final String matchId;
    private final MatchRules rules;
    private final Seat seatA;
    private final Seat seatB;
    private final TurnListener listener;
    private final Game game;
    private final List<TurnMoves> moves = new ArrayList<>();

    public MatchRunner(String matchId, MatchRules rules, BotConnection botA, BotConnection botB,
            TurnListener listener) {
        this.matchId = matchId;
        this.rules = rules;
        this.seatA = new Seat(Player.A, botA);
        this.seatB = new Seat(Player.B, botB);
        this.listener = listener;
        this.game = new Game(rules.game());
    }

    public MatchResult run() throws InterruptedException {
        while (!game.isFinished()) {
            playTurn();
            listener.onTurn(game.state(), seatA.missedInARow, seatB.missedInARow);
            if (hasFailed(seatA) || hasFailed(seatB)) {
                return forfeit();
            }
            Thread.sleep(rules.turnPause());
        }
        return result(game.state().leader(), EndReason.TURNS_PLAYED);
    }

    private void playTurn() throws InterruptedException {
        GameState state = game.state();
        long deadline = System.nanoTime() + rules.turnLimit().toNanos();
        // Ask both first, then wait: the bots think at the same time and share one deadline.
        CompletableFuture<Move> answerA = ask(seatA, state);
        CompletableFuture<Move> answerB = ask(seatB, state);
        Move moveA = await(seatA, answerA, deadline);
        Move moveB = await(seatB, answerB, deadline);

        game.play(moveA, moveB);
        moves.add(new TurnMoves(moveA, moveB));
    }

    private CompletableFuture<Move> ask(Seat seat, GameState state) {
        return seat.bot.requestMove(new TurnRequest(matchId, seat.player, state));
    }

    /** Returns the bot's move, or STAY when it did not provide a valid one in time. */
    private Move await(Seat seat, CompletableFuture<Move> answer, long deadline)
            throws InterruptedException {
        try {
            long remaining = Math.max(0, deadline - System.nanoTime());
            Move move = answer.get(remaining, TimeUnit.NANOSECONDS);
            seat.missedInARow = 0;
            return move;
        } catch (TimeoutException e) {
            seat.missedInARow++;
        } catch (ExecutionException e) {
            seat.missedInARow++;
            seat.disconnected = e.getCause() instanceof BotDisconnectedException;
        }
        return Move.STAY;
    }

    private boolean hasFailed(Seat seat) {
        return seat.disconnected || seat.missedInARow >= rules.maxMissedTurns();
    }

    private MatchResult forfeit() {
        Player winner = null;
        if (!hasFailed(seatA)) {
            winner = Player.A;
        } else if (!hasFailed(seatB)) {
            winner = Player.B;
        }
        boolean disconnected = seatA.disconnected || seatB.disconnected;
        return result(winner, disconnected ? EndReason.DISCONNECTED : EndReason.MISSED_TURNS);
    }

    private MatchResult result(Player winner, EndReason reason) {
        return new MatchResult(winner, reason, moves, game.state());
    }
}
