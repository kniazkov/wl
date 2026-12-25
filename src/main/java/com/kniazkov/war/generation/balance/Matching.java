package com.kniazkov.war.generation.balance;

import java.util.Arrays;

/** Максимальное число разных замков по срокам штурма с шансом захвата от половины. */
record Matching(int size, int round, int early) {
    static Matching find(int[][] likely, int deadline) {
        if (deadline == Board.NEVER) {
            return new Matching(0, Board.NEVER, 0);
        }
        int[] rounds = Arrays.stream(likely).flatMapToInt(Arrays::stream)
                .filter(value -> value != Board.NEVER).distinct().sorted().toArray();
        int left = 0;
        int right = rounds.length - 1;
        int total = count(likely, rounds[right]);
        while (left < right) {
            int middle = (left + right) >>> 1;
            if (count(likely, rounds[middle]) == total) {
                right = middle;
            } else {
                left = middle + 1;
            }
        }
        return new Matching(total, rounds[left], count(likely, deadline));
    }

    private static int count(int[][] times, int limit) {
        int[] owner = new int[times[0].length];
        Arrays.fill(owner, -1);
        int size = 0;
        for (int start = 0; start < times.length; start++) {
            if (assign(start, times, limit, owner, new boolean[times.length])) {
                size++;
            }
        }
        return size;
    }

    // Текущий претендент может освободить занятую цель, если прежнему найдётся другая.
    private static boolean assign(int start, int[][] times, int limit, int[] owner, boolean[] seen) {
        if (seen[start]) {
            return false;
        }
        seen[start] = true;
        for (int target = 0; target < owner.length; target++) {
            if (times[start][target] <= limit
                    && (owner[target] < 0 || assign(owner[target], times, limit, owner, seen))) {
                owner[target] = start;
                return true;
            }
        }
        return false;
    }
}
