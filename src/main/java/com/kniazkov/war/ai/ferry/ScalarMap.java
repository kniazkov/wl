package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.movement.MovementAllowance;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.rules.movement.OrdinaryCell;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.List;
import java.util.function.IntConsumer;

/** Ленивые индексы одной проекции для одиночного расчёта сроков, без изменения карты. */
final class ScalarMap {
    private static final List<Direction> DIRECTIONS = List.of(Direction.NORTH_WEST, Direction.WEST,
            Direction.SOUTH_WEST, Direction.SOUTH, Direction.SOUTH_EAST, Direction.EAST,
            Direction.NORTH_EAST, Direction.NORTH);
    private final FleetBoard board;
    private final Unit unit;
    private final int size;
    private final Cell[] cells;
    private final int[] canonical;
    private final byte[] prices;
    private final int[] refills;
    private final MovementProfile profile;
    private final boolean doubled;

    ScalarMap(FleetBoard board, Unit unit) {
        this.board = board;
        this.unit = unit;
        size = board.map().size();
        int count = size * size;
        cells = new Cell[count];
        canonical = new int[count];
        prices = new byte[count];
        refills = new int[count];
        profile = new TravelParty(board.catalog(), List.of(unit)).profile();
        doubled = MovementAllowance.doubled(List.of(unit));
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

    private int site(int index) {
        if (canonical[index] == 0) {
            canonical[index] = index(board.site(cell(index))) + 1;
        }
        return canonical[index] - 1;
    }

    void neighbors(int from, IntConsumer visit) {
        var origin = cell(from);
        if (board.castle(origin)) {
            for (var neighbor : board.neighbors(origin)) {
                visit.accept(site(index(neighbor)));
            }
            return;
        }
        for (var direction : DIRECTIONS) {
            int x = origin.x() + direction.dx();
            int y = origin.y() + direction.dy();
            if (x >= 0 && x < size && y >= 0 && y < size) {
                visit.accept(site(y * size + x));
            }
        }
    }

    int price(int index) {
        if (prices[index] == 0) {
            prices[index] = (byte) OrdinaryCell.price(board, unit, profile, cell(index));
        }
        return prices[index];
    }

    int refill(int index) {
        if (refills[index] == 0) {
            // На исходной клетке эта проверка также учитывает самого движущегося воина.
            boolean faster = doubled || MovementAllowance.doubled(board.units(cell(index)));
            refills[index] = MovementAllowance.full(unit, faster);
        }
        return refills[index];
    }
}
