package botsarena.web;

import botsarena.game.GameState;
import botsarena.game.Player;
import botsarena.game.Position;
import botsarena.match.Replay;
import botsarena.storage.ArenaStore;
import botsarena.storage.MatchSummary;
import botsarena.storage.SavedMatch;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import java.util.List;

/** Read-only HTTP API used by the page: ranking, recent matches and replays. */
public final class ApiRoutes {

    private static final int RECENT_MATCHES = 20;

    record MatchView(String id, String botA, String botB, String winner, String reason,
            int scoreA, int scoreB, int turns, long finishedAt) {

        static MatchView of(MatchSummary match) {
            return new MatchView(match.id(), match.botA(), match.botB(),
                    match.winner() == null ? null : match.winner().name(), match.reason().name(),
                    match.scoreA(), match.scoreB(), match.turns(),
                    match.finishedAt().toEpochMilli());
        }
    }

    record FrameView(int turn, Position positionA, Position positionB, List<String> rows,
            int scoreA, int scoreB) {

        static FrameView of(GameState state) {
            return new FrameView(state.turn(), state.positionA(), state.positionB(), state.rows(),
                    state.score(Player.A), state.score(Player.B));
        }
    }

    record ReplayView(MatchView match, List<FrameView> frames) {
    }

    private final ArenaStore store;

    public ApiRoutes(ArenaStore store) {
        this.store = store;
    }

    public void register(Javalin app) {
        app.get("/api/ranking", ctx -> ctx.json(store.ranking()));
        app.get("/api/matches", ctx -> ctx.json(
                store.recentMatches(RECENT_MATCHES).stream().map(MatchView::of).toList()));
        app.get("/api/matches/{id}", this::replay);
    }

    /** The server replays the match, so the rules of the game exist in one place only. */
    private void replay(Context ctx) {
        SavedMatch saved = store.findMatch(ctx.pathParam("id"))
                .orElseThrow(() -> new NotFoundResponse("No such match"));
        List<FrameView> frames = Replay.states(saved.game(), saved.moves()).stream()
                .map(FrameView::of).toList();
        ctx.json(new ReplayView(MatchView.of(saved.summary()), frames));
    }
}
