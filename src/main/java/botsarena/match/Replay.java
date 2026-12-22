package botsarena.match;

import botsarena.game.Game;
import botsarena.game.GameConfig;
import botsarena.game.GameState;
import java.util.ArrayList;
import java.util.List;

/** Rebuilds a match from its moves; works because the game engine is deterministic. */
public final class Replay {

    private Replay() {
    }

    /** Returns the initial state followed by the state after every turn. */
    public static List<GameState> states(GameConfig config, List<TurnMoves> moves) {
        Game game = new Game(config);
        List<GameState> states = new ArrayList<>();
        states.add(game.state());
        for (TurnMoves turn : moves) {
            game.play(turn.a(), turn.b());
            states.add(game.state());
        }
        return states;
    }
}
