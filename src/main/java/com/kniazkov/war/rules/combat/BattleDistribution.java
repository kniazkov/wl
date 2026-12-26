package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.side.Side;
import java.math.BigDecimal;
import java.util.List;

/**
 * Точное распределение исходов одного удара.
 * @param attacker атакующая сторона
 * @param branches исходы с ненулевой массой
 */
public record BattleDistribution(Side attacker, List<Branch> branches) {
    /** Фиксирует ветви и проверяет сохранение полной вероятности. */
    public BattleDistribution {
        branches = List.copyOf(branches);
        if (branches.stream().map(Branch::probability).reduce(BigDecimal.ZERO, BigDecimal::add)
                .compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("Сумма вероятностей должна быть равна единице");
        }
    }

    /**
     * Сворачивает распределение к прежним штрафам за потери. Потраченную
     * «Неуязвимость» учитываем один раз и при последующей гибели воина.
     * @return вероятность победы и средние потери обеих сторон
     */
    public BattleEstimate summary() {
        var victory = BigDecimal.ZERO;
        var loss = BigDecimal.ZERO;
        var damage = BigDecimal.ZERO;
        for (var branch : branches) {
            if (branch.outcome().victory()) {
                victory = victory.add(branch.probability());
            }
            loss = loss.add(branch.probability().multiply(BigDecimal.valueOf(cost(branch.outcome(), true))));
            damage = damage.add(branch.probability().multiply(BigDecimal.valueOf(cost(branch.outcome(), false))));
        }
        return new BattleEstimate(victory, loss, damage);
    }

    private int cost(BattleOutcome outcome, boolean own) {
        var dead = outcome.casualties().stream().map(Casualty::unit)
                .filter(unit -> (unit.owner() == attacker) == own).toList();
        var alive = outcome.survivors().stream().map(PlacedFighter::unit)
                .filter(unit -> (unit.owner() == attacker) == own).toList();
        long spent = java.util.stream.Stream.concat(dead.stream(), alive.stream())
                .filter(unit -> outcome.protectedFighters().contains(unit.id())).count();
        return dead.stream().mapToInt(BattleLine::casualtyValue).sum()
                + Math.toIntExact(spent) * Bonus.INVULNERABILITY.value();
    }

    /**
     * Один исход после объединения одинаковых состояний.
     * @param outcome состояние продолжения
     * @param probability точная сумма вероятностей всех путей к нему
     */
    public record Branch(BattleOutcome outcome, BigDecimal probability) {
        /** Удаляет только незначащие нули, без округления. */
        public Branch {
            if (probability.signum() <= 0 || probability.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("Недопустимая вероятность исхода");
            }
            probability = probability.stripTrailingZeros();
        }
    }
}
