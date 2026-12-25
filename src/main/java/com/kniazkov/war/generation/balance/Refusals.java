package com.kniazkov.war.generation.balance;

import com.kniazkov.war.generation.balance.BalanceResult.Failure;
import java.util.LinkedHashMap;
import java.util.Map;

/** При одинаковом числе отказов побеждает первый в порядке проверки. */
final class Refusals {
    private final Map<Failure, Integer> counts = new LinkedHashMap<>();

    void add(Failure reason) {
        counts.merge(reason, 1, Integer::sum);
    }

    Failure main() {
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
    }

    int frequency() {
        return counts.get(main());
    }
}
