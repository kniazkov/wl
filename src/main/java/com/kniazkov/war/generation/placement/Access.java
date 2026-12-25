package com.kniazkov.war.generation.placement;

/** Минимальное время подхода от любого замка и районы, куда можно высадиться с общего моря. */
final class Access {
    private static final int ROUND = 12;
    private static final int NEVER = Integer.MAX_VALUE;

    private final Board board;
    private final GroundTimes ground;
    private final boolean[] byShip;

    Access(Board board, int sea) {
        this.board = board;
        ground = new GroundTimes(board, ROUND);
        ground.add(board.castles, NEVER);
        byShip = new boolean[board.steps.length];
        if (sea != 0) {
            land(sea);
        }
    }

    // Вход в храм или библиотеку стоит два очка независимо от прежней местности.
    int visit(int position) {
        int best = NEVER;
        for (int offset : board.around) {
            best = Math.min(best, ground.at(position + offset));
        }
        return best == NEVER ? NEVER : ground.advance(best, 2);
    }

    boolean onFoot(int position) {
        return ground.at(position) != NEVER;
    }

    boolean accessible(int position) {
        return onFoot(position) || byShip[position];
    }

    // Один и тот же водоём уже соединяет города разных островов. Для высадки нужен свободный берег.
    private void land(int sea) {
        int[] queue = new int[board.steps.length];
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
