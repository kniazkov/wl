package com.kniazkov.war.ai.ferry;

/** Метки одного воина: правило доминирования P07 с сохранением возможного удвоенного остатка. */
final class ScalarLabels {
    private final int balances;
    private final int[] rounds;

    ScalarLabels(int cells, int maximum) {
        balances = maximum + 1;
        rounds = new int[cells * balances];
    }

    boolean known(int cell, int points, int round) {
        return rounds[cell * balances + points] == round + 1;
    }

    boolean accept(int cell, int points, int round, int refill) {
        int offset = cell * balances;
        int value = round + 1;
        for (int other = 0; other < balances; other++) {
            int existing = rounds[offset + other];
            if (existing != 0 && dominates(existing, other, value, points, refill)) {
                return false;
            }
        }
        for (int other = 0; other < balances; other++) {
            int existing = rounds[offset + other];
            if (existing != 0 && dominates(value, points, existing, other, refill)) {
                rounds[offset + other] = 0;
            }
        }
        rounds[offset + points] = value;
        return true;
    }

    private static boolean dominates(int aRound, int aPoints, int bRound, int bPoints, int refill) {
        return aRound <= bRound && (aPoints >= bPoints || aRound < bRound && refill >= bPoints);
    }
}
