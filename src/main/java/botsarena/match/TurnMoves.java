package botsarena.match;

import botsarena.game.Move;

/** The moves actually played in one turn; a list of these is enough to replay a match. */
public record TurnMoves(Move a, Move b) {
}
