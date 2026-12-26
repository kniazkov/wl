package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import java.util.Set;

/** Ленивые неизменяемые сведения о клетке в одном равномерном запросе P03. */
final class UniformRouteGrid {
    private final RouteCells rules;
    private final RouteBoard board;
    private final TravelParty.UniformPace pace;
    private final Set<Cell> previous;
    private final int size;
    private final Cell[] cells;
    private final int[] canonical;
    private final int[] costs;
    private final byte[] benefits;
    private final byte[] overlaps;

    UniformRouteGrid(RouteCells rules, TravelParty.UniformPace pace, Set<Cell> previous) {
        this.rules = rules;
        board = rules.group().board();
        this.pace = pace;
        this.previous = previous;
        size = board.map().size();
        cells = new Cell[size * size];
        canonical = new int[cells.length];
        costs = new int[cells.length];
        benefits = new byte[cells.length];
        overlaps = new byte[cells.length];
    }

    int count() {
        return cells.length;
    }

    int index(Cell cell) {
        return cell.y() * size + cell.x();
    }

    Cell cell(int index) {
        var result = cells[index];
        if (result == null) {
            result = new Cell(index % size, index / size);
            cells[index] = result;
        }
        return result;
    }

    int site(Cell cell) {
        int index = index(cell);
        if (canonical[index] == 0) {
            canonical[index] = index(board.site(cell)) + 1;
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

    Iterable<Cell> neighbors(int index) {
        // Тот же обход, что в исходном поиске, включая кольца замков и исходный порядок соседей.
        return board.neighbors(cell(index));
    }

    boolean ground(int index) {
        return board.map().hasGround(cell(index));
    }
}
