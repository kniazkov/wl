package com.kniazkov.war.ai.knights;

import java.util.Arrays;
import java.util.List;

/** Сначала усиливаем слабейшего полевого командира, затем сравниваем защиту и ценность долей. */
final class Balance implements Comparable<Balance> {
    private final int[] command;
    private final int[] values;
    private final double rescue;
    private final int benefit;
    private final int kept;

    Balance(List<Share> shares, int field) {
        command = new int[field < 2 ? 0 : field];
        values = new int[shares.size()];
        int next = 0;
        double saved = 0;
        int useful = 0;
        int retained = 0;
        for (int i = 0; i < shares.size(); i++) {
            var share = shares.get(i);
            if (field >= 2 && share.task().field()) {
                command[next++] = share.command();
            }
            if (share.shields() > 0) {
                saved += share.task().rescue();
            }
            values[i] = share.value();
            useful += share.benefit();
            retained += share.kept();
        }
        Arrays.sort(command);
        Arrays.sort(values);
        rescue = saved;
        benefit = useful;
        kept = retained;
    }

    int compareBenefit(Balance other) {
        int result = Arrays.compare(command, other.command);
        if (result == 0) {
            result = Double.compare(rescue, other.rescue);
        }
        if (result == 0) {
            result = Arrays.compare(values, other.values);
        }
        return result == 0 ? Integer.compare(benefit, other.benefit) : result;
    }

    @Override
    public int compareTo(Balance other) {
        int result = compareBenefit(other);
        return result == 0 ? Integer.compare(kept, other.kept) : result;
    }
}
