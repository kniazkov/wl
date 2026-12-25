package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Насколько один видимый полевой резерв может ухудшить прогноз к следующему штурму. */
final class Counterplay {
    static final Counterplay NONE = new Counterplay(Map.of());

    private final List<Map.Entry<Cell, Double>> losses;

    Counterplay(Map<Cell, Double> costs) {
        // Второй ответ нужен, если один и тот же резерв успевает к обеим целям.
        losses = Map.copyOf(costs).entrySet().stream()
                .sorted(Map.Entry.<Cell, Double>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry::getKey, Cell.ROW_ORDER))
                .limit(2).toList();
    }

    static Counterplay forecast(Objective goal, int walls, List<Company> forces, double score,
                                List<Threats.Support> options) {
        if (options.isEmpty()) {
            return NONE;
        }
        var waves = forces.stream().map(Company::attack).toList();
        double gain = gain(goal, waves);
        if (gain <= 0) {
            return NONE;
        }
        var costs = new LinkedHashMap<Cell, Double>();
        for (var option : options.stream().distinct().toList()) {
            var troops = new ArrayList<>(goal.units());
            troops.addAll(option.units());
            var target = new Objective(goal.cell(), goal.owner(), troops, BattleLine.visible(troops, walls),
                    goal.gain(), goal.victory());
            // Сохраняем исходную поправку на срок подхода и продолжение приказа.
            double lost = score * Math.clamp(1 - gain(target, waves) / gain, 0, 1);
            costs.merge(option.origin(), lost, Math::max);
        }
        return new Counterplay(costs);
    }

    private static double gain(Objective goal, List<BattleLine> waves) {
        var battle = BattleEstimate.calculate(waves, goal.defense());
        if (battle.victory().signum() == 0) {
            return 0;
        }
        return goal.gain(battle, 0, waves);
    }

    double loss() {
        return losses.isEmpty() ? 0 : losses.getFirst().getValue();
    }

    private double alternative() {
        return losses.size() < 2 ? 0 : losses.getLast().getValue();
    }

    double together(Counterplay other) {
        if (losses.isEmpty() || other.losses.isEmpty()
                || !losses.getFirst().getKey().equals(other.losses.getFirst().getKey())) {
            return loss() + other.loss();
        }
        return Math.max(loss() + other.alternative(), alternative() + other.loss());
    }
}
