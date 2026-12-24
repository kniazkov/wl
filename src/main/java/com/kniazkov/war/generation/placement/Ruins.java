package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import java.util.Arrays;

/** Выбирает удалённые от замков места, сохраняя пешие пути и подходы к остальным руинам. */
final class Ruins {
    private static final int FORBIDDEN = Integer.MIN_VALUE;

    private final Board board;
    private final int[] score;

    Ruins(Board board, Access access) {
        this.board = board;
        score = new int[board.steps.length];
        Arrays.fill(score, FORBIDDEN);
        for (int i = 0; i < score.length; i++) {
            if (board.free(i) && access.accessible(i) && safe(i)) {
                score[i] = value(access, i);
            }
        }
    }

    boolean place(int count) {
        int spacing = (int) Math.sqrt(board.terrain.land().land() / Math.max(1, count));
        int radius = Math.max(1, Math.min(board.size / 8, spacing));
        for (int i = 0; i < count; i++) {
            int best = choose();
            if (best < 0) {
                return false;
            }
            board.place(best, Type.RUINS);
            separate(best, radius);
        }
        return true;
    }

    private int choose() {
        int best = -1;
        for (int i = 0; i < score.length; i++) {
            if (score[i] != FORBIDDEN && (best < 0 || score[i] > score[best])) {
                best = i;
            }
        }
        return best;
    }

    // До дорог любой шаг стоит хотя бы два очка. Из 12 оставляем два на поединок.
    // Пять шагов от ближайшей клетки замка и ещё одна клетка до руин опасны даже при полёте.
    private boolean safe(int position) {
        for (int start : board.starts) {
            if (board.distanceToCastle(position, start) <= 6) {
                return false;
            }
        }
        return connected(position);
    }

    // Все оставшиеся соседи образуют одну дугу или полное кольцо. Любой путь через центр
    // тогда можно заменить обходом по этому кольцу. Проход не закроется и при нескольких руинах.
    private boolean connected(int position) {
        int groups = 0;
        int last = board.around[board.around.length - 1];
        boolean previous = board.steps[position + last] > 0;
        for (int offset : board.around) {
            boolean ground = board.steps[position + offset] > 0;
            if (ground && !previous) {
                groups++;
            }
            previous = ground;
        }
        return groups == 1 || groups == 0 && previous;
    }

    private int value(Access access, int position) {
        int travel = access.onFoot(position) ? Math.min(60, access.visit(position)) : 60;
        int cover = board.steps[position] == 4 ? 5 : 0;
        for (int offset : board.around) {
            int next = position + offset;
            if (board.steps[next] > 0 && board.terrain.map().terrain(board.cell(next)) == Terrain.FOREST) {
                cover++;
            }
        }
        return travel + cover + board.random.nextInt(10) - board.crowding(position) * 5;
    }

    // Кольцо выбранных руин остаётся свободным от других руин. Дальше расстояние лишь влияет на вес.
    private void separate(int position, int radius) {
        int x = position % board.stride;
        int y = position / board.stride;
        for (int row = Math.max(1, y - radius); row <= Math.min(board.size, y + radius); row++) {
            for (int col = Math.max(1, x - radius); col <= Math.min(board.size, x + radius); col++) {
                int next = row * board.stride + col;
                if (score[next] != FORBIDDEN) {
                    int distance = board.distance(position, next);
                    score[next] = distance <= 1 ? FORBIDDEN : score[next] - (radius - distance) * 4;
                }
            }
        }
    }
}
