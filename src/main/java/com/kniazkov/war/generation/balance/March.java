package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.Arrays;

/**
 * Время в очках с учётом сгоревших остатков. Состояние задают клетка и множество уже
 * посещённых храмов. Для каждого состояния достаточно самого раннего прихода.
 */
final class March {
    // Шаг стоит до 6 очков, перед ним может сгореть до 5. Очереди на 12 сроков не пересекаются.
    private final int[] heads = new int[12];
    private final Board board;
    private final int[] time;
    private final int[] next;
    private int pending;

    March(Board board) {
        this.board = board;
        time = new int[board.area << (board.levels - 1)];
        next = new int[time.length];
    }

    void search(Cell origin, MovementProfile profile, int points) {
        Arrays.fill(heads, -1);
        Arrays.fill(time, Board.NEVER);
        pending = 0;
        var home = board.square(origin);
        for (int tile : home) {
            offer(tile, 0);
        }
        int[] costs = board.costs(profile);
        for (int now = 0; pending > 0; now++) {
            int slot = now % heads.length;
            int rest = points - now % points;
            while (heads[slot] >= 0) {
                int state = heads[slot];
                heads[slot] = next[state];
                pending--;
                advance(state, costs, rest, home);
            }
        }
    }

    private void advance(int state, int[] costs, int rest, int[] home) {
        int tile = state % board.area;
        int mask = state / board.area;
        for (int step : board.steps) {
            int to = tile + step;
            int price = costs[to];
            if (price > 0) {
                int visited = mask | board.temples[to];
                offer(visited * board.area + to, time[state] + price + (price > rest ? rest : 0));
            } else if (mask != 0 && board.castle[to] && time[mask * board.area + home[0]] == Board.NEVER) {
                returnHome(home, to, mask, time[state] + 2 + (rest < 2 ? rest : 0));
            }
        }
    }

    private void returnHome(int[] home, int to, int mask, int arrival) {
        for (int tile : home) {
            if (tile == to) {
                for (int start : home) {
                    offer(mask * board.area + start, arrival);
                }
                return;
            }
        }
    }

    // Все входы в одно состояние имеют одну цену. Сгорание остатка сохраняет порядок прихода.
    private void offer(int state, int arrival) {
        if (time[state] == Board.NEVER) {
            time[state] = arrival;
            int slot = arrival % heads.length;
            next[state] = heads[slot];
            heads[slot] = state;
            pending++;
        }
    }

    int spent(int tile) {
        return time[tile];
    }

    int earliest(int[] ring) {
        int best = Board.NEVER;
        for (int tile : ring) {
            for (int state = tile; state < time.length; state += board.area) {
                best = Math.min(best, time[state]);
            }
        }
        return best;
    }

    // По каждому числу благословений оставляем самый ранний штурм именно с этой клетки.
    int[] assaults(int tile, int pace, int reserve) {
        int[] rounds = new int[board.levels];
        Arrays.fill(rounds, Board.NEVER);
        for (int state = tile; state < time.length; state += board.area) {
            if (time[state] != Board.NEVER) {
                int blessings = Integer.bitCount(state / board.area);
                int round = attack(time[state], pace, reserve);
                rounds[blessings] = Math.min(rounds[blessings], round);
            }
        }
        return rounds;
    }

    static int attack(int spent, int pace, int reserve) {
        int round = spent / pace + 1;
        return spent % pace + 2 > reserve ? round + 1 : round;
    }
}
