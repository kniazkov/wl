package com.kniazkov.war.rules.combat;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** Динамика по достижимым очередям; случайные числа из партии не используются. */
final class BattleSearch {
    private static final BigDecimal PAIR = new BigDecimal("0.04");
    private final BattleScenario scenario;

    BattleSearch(BattleScenario scenario) {
        this.scenario = scenario;
    }

    BattleDistribution calculate() {
        var current = new LinkedHashMap<DuelState, BigDecimal>();
        var outcomes = new LinkedHashMap<BattleOutcome, BigDecimal>();
        current.put(DuelState.start(scenario), BigDecimal.ONE);
        while (!current.isEmpty()) {
            var next = new LinkedHashMap<DuelState, BigDecimal>();
            current.forEach((state, mass) -> {
                if (state.terminal()) {
                    var outcome = new BattleContinuation(scenario, state).finish();
                    outcomes.merge(outcome, mass, BigDecimal::add);
                } else {
                    expand(state.ordered(scenario.ground()), mass, next);
                }
            });
            current = next;
        }
        return new BattleDistribution(scenario.attacker(), outcomes.entrySet().stream()
                .map(entry -> new BattleDistribution.Branch(entry.getKey(), entry.getValue())).toList());
    }

    private void expand(DuelState state, BigDecimal probability, Map<DuelState, BigDecimal> next) {
        int wins = state.wins(scenario);
        if (wins > 0) {
            next.merge(state.next(scenario, true), probability.multiply(PAIR).multiply(BigDecimal.valueOf(wins)),
                    BigDecimal::add);
        }
        if (wins < 25) {
            next.merge(state.next(scenario, false), probability.multiply(PAIR).multiply(BigDecimal.valueOf(25 - wins)),
                    BigDecimal::add);
        }
    }
}
