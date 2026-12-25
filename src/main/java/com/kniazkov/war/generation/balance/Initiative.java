package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.side.Side;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Подстановка цветов. Для стороны важен только набор соперников, успевших походить до неё.
 * Для каждой перестановки остаётся сделать по одному обращению к таблице на игрока.
 */
final class Initiative {
    private final int[][] priority;
    private final int deadline;
    private final List<Integer> orders = new ArrayList<>();
    private int early;
    private int total;

    Initiative(int[][] any, int[][] likely, int deadline) {
        this.deadline = deadline;
        priority = new int[any.length][1 << any.length];
        for (int i = 0; i < any.length; i++) {
            Arrays.fill(priority[i], Board.NEVER);
            for (int j = 0; j < any[i].length; j++) {
                consider(any, i, j, likely[i][j]);
            }
        }
        enumerate(0, 0, 0, 0);
    }

    private void consider(int[][] any, int start, int target, int turn) {
        if (turn == Board.NEVER) {
            return;
        }
        int rivals = 0;
        for (int i = 0; i < any.length; i++) {
            if (i != start) {
                if (any[i][target] < turn) {
                    return;
                }
                if (any[i][target] == turn) {
                    rivals |= 1 << i;
                }
            }
        }
        int[] row = priority[start];
        for (int before = 0; before < row.length; before++) {
            if ((before & rivals) == 0) {
                row[before] = Math.min(row[before], turn);
            }
        }
    }

    // Номер очереди хранится в трёх битах на замок. Перебираем включённые цвета в порядке хода.
    private void enumerate(int before, int order, int fast, int count) {
        int rank = Integer.bitCount(before);
        if (rank == priority.length) {
            remember(order, fast, count);
            return;
        }
        for (int i = 0; i < priority.length; i++) {
            int bit = 1 << i;
            if ((before & bit) == 0) {
                int turn = priority[i][before];
                int next = turn == Board.NEVER ? 0 : 1;
                enumerate(before | bit, order | rank << (3 * i), fast + (turn <= deadline ? next : 0), count + next);
            }
        }
    }

    private void remember(int order, int fast, int count) {
        if (fast > early || fast == early && count > total) {
            early = fast;
            total = count;
            orders.clear();
        }
        if (fast == early && count == total) {
            orders.add(order);
        }
    }

    int early() {
        return early;
    }

    int total() {
        return total;
    }

    int choices() {
        return orders.size();
    }

    List<Side> colors(List<Side> sides, RandomGenerator random) {
        int order = orders.size() == 1 ? orders.getFirst() : orders.get(random.nextInt(orders.size()));
        var colors = new ArrayList<Side>();
        for (int i = 0; i < sides.size(); i++) {
            colors.add(sides.get((order >>> (3 * i)) & 7));
        }
        return List.copyOf(colors);
    }

    int priority(int start, List<Side> colors) {
        int before = 0;
        for (int i = 0; i < colors.size(); i++) {
            if (colors.get(i).compareTo(colors.get(start)) < 0) {
                before |= 1 << i;
            }
        }
        return priority[start][before];
    }
}
