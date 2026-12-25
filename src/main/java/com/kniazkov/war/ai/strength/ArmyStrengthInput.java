package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/**
 * Неизменяемые входы P08: готовые сроки P07 и начальная личная сила бойцов.
 * @param sides участвующие стороны, в том числе стороны без войск
 * @param fighters сведения о бойцах и всех рассматриваемых замках
 * @param halfLife число раундов, за которое вклад уменьшается вдвое
 */
public record ArmyStrengthInput(Set<Side> sides, List<FighterTiming> fighters, double halfLife) {
    /** Начальный период полуспада для балансировки первой версии. */
    public static final double DEFAULT_HALF_LIFE = 3.0;

    /** Фиксирует вход и проверяет общий период полуспада. */
    public ArmyStrengthInput {
        sides = Set.copyOf(sides);
        fighters = List.copyOf(fighters);
        if (!Double.isFinite(halfLife) || halfLife <= 0) {
            throw new IllegalArgumentException("Период полуспада должен быть положительным и конечным");
        }
        var owners = new HashMap<UnitId, Side>();
        for (var fighter : fighters) {
            if (!sides.contains(fighter.owner())
                    || !sides.containsAll(fighter.targets().stream().map(TargetTiming::owner).toList())) {
                throw new IllegalArgumentException("Неизвестная сторона в сроках штурма");
            }
            if (fighter.fighter() instanceof FighterRef.Own own) {
                var previous = owners.putIfAbsent(own.id(), fighter.owner());
                if (previous != null && previous != fighter.owner()) {
                    throw new IllegalArgumentException("Один собственный номер принадлежит разным сторонам");
                }
            }
        }
    }

    /**
     * Собирает сроки P07 для известной географии одного снимка.
     * @param graph факты одного наблюдателя
     * @return оценки личной силы и времени для всех известных сторон
     */
    public static ArmyStrengthInput from(PositionGraph graph) {
        return new ArmyTimings(graph.facts()).capture(DEFAULT_HALF_LIFE);
    }

}
