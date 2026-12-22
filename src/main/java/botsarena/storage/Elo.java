package botsarena.storage;

/**
 * The Elo rating system: a win over a stronger opponent is worth more than one over a weaker.
 */
final class Elo {

    static final double INITIAL_RATING = 1000;
    /** The most points a single match can change. */
    private static final double K = 32;

    private Elo() {
    }

    /** @param score 1 for a win, 0.5 for a draw, 0 for a loss */
    static double gain(double rating, double opponentRating, double score) {
        double expectedScore = 1 / (1 + Math.pow(10, (opponentRating - rating) / 400));
        return K * (score - expectedScore);
    }
}
