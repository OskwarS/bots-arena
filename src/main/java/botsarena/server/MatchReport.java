package botsarena.server;

import botsarena.match.MatchResult;

/** A finished match together with the names of the bots that played it. */
public record MatchReport(String matchId, String botA, String botB, MatchResult result) {
}
