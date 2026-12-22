package botsarena.bots;

import java.util.List;

public final class Strategies {

    public static final List<String> NAMES =
            List.of("greedy", "hunter", "sweeper", "random", "broken");

    private Strategies() {
    }

    public static Strategy byName(String name) {
        return switch (name) {
            case "greedy" -> new GreedyStrategy();
            case "hunter" -> new HunterStrategy();
            case "sweeper" -> new SweeperStrategy();
            case "random" -> new RandomStrategy();
            case "broken" -> new BrokenStrategy();
            default -> throw new IllegalArgumentException(
                    "Unknown strategy: " + name + ", available: " + NAMES);
        };
    }
}
