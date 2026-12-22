package botsarena.game;

public record GameConfig(int width, int height, int turns) {

    public static final GameConfig STANDARD = new GameConfig(20, 20, 200);

    public GameConfig {
        if (width < 1 || height < 1 || width * height < 2) {
            throw new IllegalArgumentException("Board must have room for two players");
        }
        if (turns < 1) {
            throw new IllegalArgumentException("Game must last at least one turn");
        }
    }

    boolean contains(Position position) {
        return position.x() >= 0 && position.x() < width
                && position.y() >= 0 && position.y() < height;
    }
}
