package com.kniazkov.war.generation.placement;

import java.util.Arrays;
import java.util.Comparator;
import java.util.PriorityQueue;

/** Минимальное время подхода от любого замка и районы, куда можно высадиться с общего моря. */
final class Access {
    private static final int ROUND = 12;
    private static final int NEVER = Integer.MAX_VALUE;

    private record Visit(int position, int time) {
    }

    private final Board board;
    private final int[] arrival;
    private final boolean[] byShip;

    Access(Board board, int sea) {
        this.board = board;
        arrival = new int[board.steps.length];
        Arrays.fill(arrival, NEVER);
        byShip = new boolean[arrival.length];
        walk();
        if (sea != 0) {
            land(sea);
        }
    }

    // Вход в храм или библиотеку стоит два очка независимо от прежней местности.
    int visit(int position) {
        int best = NEVER;
        for (int offset : board.around) {
            best = Math.min(best, arrival[position + offset]);
        }
        return best == NEVER ? NEVER : advance(best, 2);
    }

    boolean onFoot(int position) {
        return arrival[position] != NEVER;
    }

    boolean accessible(int position) {
        return onFoot(position) || byShip[position];
    }

    private void walk() {
        var queue = new PriorityQueue<>(Comparator.comparingInt(Visit::time));
        for (int origin : board.castles) {
            for (int tile : new int[] {origin, origin + 1, origin + board.stride, origin + board.stride + 1}) {
                arrival[tile] = 0;
                queue.add(new Visit(tile, 0));
            }
        }
        while (!queue.isEmpty()) {
            var step = queue.remove();
            if (step.time() != arrival[step.position()]) {
                continue;
            }
            for (int offset : board.around) {
                int next = step.position() + offset;
                int cost = board.steps[next];
                if (cost > 0) {
                    int time = advance(step.time(), cost);
                    if (time < arrival[next]) {
                        arrival[next] = time;
                        queue.add(new Visit(next, time));
                    }
                }
            }
        }
    }

    private int advance(int time, int cost) {
        int remaining = ROUND - time % ROUND;
        return time + cost + (remaining < cost ? remaining : 0);
    }

    // Один и тот же водоём уже соединяет города разных островов. Для высадки нужен свободный берег.
    private void land(int sea) {
        int[] queue = new int[arrival.length];
        int count = 0;
        for (int i = 0; i < board.waters.length; i++) {
            if (board.waters[i] == sea) {
                count = spread(i, queue, count);
            }
        }
        for (int i = 0; i < count; i++) {
            count = spread(queue[i], queue, count);
        }
    }

    private int spread(int position, int[] queue, int count) {
        int end = count;
        for (int offset : board.around) {
            int next = position + offset;
            if (board.steps[next] > 0 && !onFoot(next) && !byShip[next]) {
                byShip[next] = true;
                queue[end++] = next;
            }
        }
        return end;
    }
}
