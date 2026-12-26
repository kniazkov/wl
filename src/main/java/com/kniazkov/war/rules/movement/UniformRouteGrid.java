package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.map.MapObject;
import java.util.List;
import java.util.Set;

/** Ленивые неизменяемые сведения о клетке в одном равномерном запросе P03. */
final class UniformRouteGrid {
    private static final List<Direction> DIRECTIONS = List.of(Direction.NORTH_WEST, Direction.WEST,
            Direction.SOUTH_WEST, Direction.SOUTH, Direction.SOUTH_EAST, Direction.EAST,
            Direction.NORTH_EAST, Direction.NORTH);
    private final int[] neighbors = new int[4 * (MapObject.Type.CASTLE.size() + 1)];
    private final RouteCells rules;
    private final RouteBoard board;
    private final TravelParty.UniformPace pace;
    private final Set<Cell> previous;
    private final int size;
    private final IndexedGeometry geometry;
    private final Cell[] cells;
    private final int[] canonical;
    private final int[] costs;
    private final byte[] benefits;
    private final byte[] overlaps;

    UniformRouteGrid(RouteCells rules, TravelParty.UniformPace pace, Set<Cell> previous) {
        this(rules, pace, previous, null);
    }

    UniformRouteGrid(RouteCells rules, TravelParty.UniformPace pace, Set<Cell> previous,
                     UniformWorkspace workspace) {
        this.rules = rules;
        board = rules.group().board();
        this.pace = pace;
        this.previous = previous;
        size = board.map().size();
        geometry = board.canonicalGeometry().orElse(null);
        int count = size * size;
        cells = geometry == null ? new Cell[count] : null;
        canonical = geometry == null ? new int[count] : null;
        costs = workspace == null ? new int[count] : workspace.costs();
        benefits = workspace == null ? new byte[count] : workspace.benefits();
        overlaps = workspace == null ? new byte[count] : workspace.overlaps();
    }

    int count() {
        return costs.length;
    }

    int index(Cell cell) {
        return cell.y() * size + cell.x();
    }

    Cell cell(int index) {
        if (geometry != null) {
            return geometry.cell(index);
        }
        var result = cells[index];
        if (result == null) {
            result = new Cell(index % size, index / size);
            cells[index] = result;
        }
        return result;
    }

    private int site(int index) {
        if (geometry != null) {
            return geometry.site(index);
        }
        if (canonical[index] == 0) {
            canonical[index] = index(board.site(cell(index))) + 1;
        }
        return canonical[index] - 1;
    }

    int price(int index) {
        if (costs[index] == 0) {
            var cell = cell(index);
            costs[index] = rules.passable(cell) ? pace.cost(board.map(), cell) : TravelParty.UniformPace.BLOCKED;
        }
        return costs[index];
    }

    int benefit(int index) {
        if (benefits[index] == 0) {
            benefits[index] = (byte) (rules.benefit(cell(index)) + 1);
        }
        return benefits[index] - 1;
    }

    int overlap(int index) {
        if (overlaps[index] == 0) {
            overlaps[index] = (byte) (previous.contains(cell(index)) ? 2 : 1);
        }
        return overlaps[index] - 1;
    }

    int neighbors(int index) {
        var origin = cell(index);
        if (geometry == null ? board.castle(origin) : geometry.castle(index)) {
            return castleRing(origin);
        }
        // Единственный буфер на весь поиск. Сначала записываем сырые индексы:
        // канонизацию делаем только при чтении, сохраняя повторы и исходный порядок.
        int count = 0;
        for (var direction : DIRECTIONS) {
            int x = origin.x() + direction.dx();
            int y = origin.y() + direction.dy();
            if (inside(x, y)) {
                neighbors[count++] = y * size + x;
            }
        }
        return count;
    }

    private int castleRing(Cell origin) {
        int count = 0;
        for (var neighbor : board.neighbors(origin)) {
            neighbors[count++] = index(neighbor);
        }
        return count;
    }

    int neighbor(int index) {
        return site(neighbors[index]);
    }

    private boolean inside(int x, int y) {
        return x >= 0 && x < size && y >= 0 && y < size;
    }

    boolean ground(int index) {
        return board.map().hasGround(cell(index));
    }
}
