package botsarena.match;

import botsarena.game.GameState;

/** Told about every turn, on the match thread, so it must return quickly. */
@FunctionalInterface
public interface TurnListener {

    /** @param missedA how many turns in a row bot A has missed so far; likewise missedB */
    void onTurn(GameState state, int missedA, int missedB);
}
