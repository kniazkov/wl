package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.ArrayList;
import java.util.List;

/** Общий порядок боя до первого и перед каждым следующим поединком. */
public final class CombatOrder {
    private CombatOrder() {
    }

    /**
     * Восстанавливает порядок стека и очередь на суше.
     * @param units участники в исходном порядке стека
     * @param ground есть ли опора у цели боя
     * @return неизменяемая очередь
     */
    public static List<Unit> initial(List<Unit> units, boolean ground) {
        var order = units.stream().sorted(StackOrder.INSTANCE);
        return (ground ? order.sorted(Duel.INSTANCE.groundOrder()) : order).toList();
    }

    /**
     * Над водой и горами последний активный летающий спутник рыцаря сражается последним.
     * @param line ещё не выбывшие участники
     * @param ground есть ли суша
     * @return очередь к очередному поединку
     */
    public static List<Unit> current(List<Unit> line, boolean ground) {
        if (!ground && needsCarrier(line)) {
            for (int i = line.size() - 1; i >= 0; i--) {
                if (line.get(i).type().canFly()) {
                    var ordered = new ArrayList<>(line);
                    ordered.addLast(ordered.remove(i));
                    return List.copyOf(ordered);
                }
            }
        }
        return List.copyOf(line);
    }

    private static boolean needsCarrier(List<Unit> line) {
        return line.stream().anyMatch(unit -> unit.type().canCarryBonuses())
                && line.stream().allMatch(unit -> unit.type().canJoinGarrison())
                && line.stream().noneMatch(unit -> unit.bonuses().contains(Bonus.FLIGHT));
    }
}
