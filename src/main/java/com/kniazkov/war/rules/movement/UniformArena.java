package com.kniazkov.war.rules.movement;

import java.util.Arrays;

/** Примитивные неизменяемые метки одного запроса, с идентичностью строки вместо ссылки Node. */
final class UniformArena {
    static final int NONE = 0;
    static final int LIMIT = 65_536;
    private final int[] cells;
    private final int[] parents;
    private final int[] costs;
    private final int[] benefits;
    private final int[] overlaps;
    private final long[] serials;
    private final int[] bestRows;
    private final UniformRowHeap heap;
    private int rows;

    UniformArena(int count, int limit) {
        if (limit < 1 || limit > LIMIT) {
            throw new IllegalArgumentException("Недопустимая ёмкость арены P03");
        }
        cells = new int[limit + 1];
        parents = new int[limit + 1];
        costs = new int[limit + 1];
        benefits = new int[limit + 1];
        overlaps = new int[limit + 1];
        serials = new long[limit + 1];
        bestRows = new int[count];
        heap = new UniformRowHeap(this, limit);
    }

    int append(int cell, int parent, int cost, int benefit, int overlap, long serial) {
        if (rows == cells.length - 1) {
            return NONE;
        }
        assert parent >= NONE && parent <= rows;
        // Сначала полностью записываем строку, только затем делаем её видимой.
        // Старые строки, даже проигравшие в bestRows, остаются предками потомков.
        int row = rows + 1;
        cells[row] = cell;
        parents[row] = parent;
        costs[row] = cost;
        benefits[row] = benefit;
        overlaps[row] = overlap;
        serials[row] = serial;
        rows = row;
        return row;
    }

    boolean accept(int cell, int parent, int cost, int benefit, int overlap, long serial) {
        int row = append(cell, parent, cost, benefit, overlap, serial);
        if (row == NONE || !heap.add(row)) {
            return false;
        }
        bestRows[cell] = row;
        return true;
    }

    int best(int cell) {
        return bestRows[cell];
    }

    int cell(int row) {
        assert valid(row);
        return cells[row];
    }

    int parent(int row) {
        assert valid(row);
        return parents[row];
    }

    int cost(int row) {
        assert valid(row);
        return costs[row];
    }

    int benefit(int row) {
        assert valid(row);
        return benefits[row];
    }

    int overlap(int row) {
        assert valid(row);
        return overlaps[row];
    }

    private boolean valid(int row) {
        return row > NONE && row <= rows;
    }

    int compareOrder(int left, int right) {
        assert valid(left) && valid(right);
        return UniformLabelOrder.queue(costs[left], serials[left], costs[right], serials[right]);
    }

    int comparePreference(int left, int cost, int benefit, int overlap) {
        assert valid(left);
        return UniformLabelOrder.preference(costs[left], benefits[left], overlaps[left], cost, benefit, overlap);
    }

    int comparePreference(int left, int right) {
        return comparePreference(left, cost(right), benefit(right), overlap(right));
    }

    UniformRowHeap heap() {
        return heap;
    }

    int rows() {
        return rows;
    }

    void reset() {
        // Сбрасываем все корни доступа. После этого ни один прежний ID недействителен;
        // все столбцы новой строки записываются до чтения. Ссылок на предков или карту нет.
        Arrays.fill(bestRows, NONE);
        rows = 0;
        heap.reset();
    }
}
