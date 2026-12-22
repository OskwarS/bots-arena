package botsarena.match;

import botsarena.game.Move;
import java.util.concurrent.CompletableFuture;

/** What a match needs to know about a bot; hides how the bot is actually connected. */
public interface BotConnection {

    String name();

    /**
     * Asks for a move without blocking the caller. The future may never complete, so the caller
     * must wait with a time limit. It fails with {@link InvalidMoveException} when the bot sends
     * garbage and with {@link BotDisconnectedException} when the bot is gone.
     */
    CompletableFuture<Move> requestMove(TurnRequest request);
}
