package game.monkepo;

import java.util.List;

// Small, original map for reproducing the network behavior without the game assets.
public record World(List<String> rows, Cell start, Cell goal, int maxBatch) {
    public static final int MAX_BATCH = 8;
    public static final World DEMO = new World(
            List.of("..#...E", "..#.#..", "....#..", ".#.....", "...#..."),
            new Cell(0, 4), new Cell(6, 0), MAX_BATCH);

    public record Cell(int x, int y) {
        Cell neighbor(Direction direction) {
            return switch (direction) {
                case UP -> new Cell(x, y - 1);
                case DOWN -> new Cell(x, y + 1);
                case LEFT -> new Cell(x - 1, y);
                case RIGHT -> new Cell(x + 1, y);
            };
        }
    }

    public enum Direction { UP, DOWN, LEFT, RIGHT }

    boolean walkable(Cell at) {
        return at.y >= 0 && at.y < rows.size()
                && at.x >= 0 && at.x < rows.get(at.y).length()
                && rows.get(at.y).charAt(at.x) != '#';
    }
}
