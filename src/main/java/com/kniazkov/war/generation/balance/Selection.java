package com.kniazkov.war.generation.balance;

import com.kniazkov.war.generation.balance.BalanceResult.Selected;
import java.util.ArrayList;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** Одна жеребьёвка среди лучших расстановок, вторая среди цветов только для победителя. */
final class Selection {
    private final ArrayList<Candidate> best = new ArrayList<>();

    void include(Candidate candidate) {
        if (!best.isEmpty()) {
            int order = candidate.ranking().compareTo(best.getFirst().ranking());
            if (order < 0) {
                return;
            }
            if (order > 0) {
                best.clear();
            }
        }
        if (best.stream().noneMatch(candidate::same)) {
            best.add(candidate);
        }
    }

    Optional<Selected> choose(int attempts, RandomGenerator random) {
        if (best.isEmpty()) {
            return Optional.empty();
        }
        int index = best.size() == 1 ? 0 : random.nextInt(best.size());
        return Optional.of(best.get(index).choose(attempts, random));
    }
}
