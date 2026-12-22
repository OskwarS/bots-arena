package botsarena.match;

import botsarena.game.GameState;
import botsarena.game.Player;

/** A question to a bot: "you are this player, this is the board, what is your move?" */
public record TurnRequest(String matchId, Player you, GameState state) {

    public int turn() {
        return state.turn();
    }
}
