package com.kniazkov.war.ai.knights;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.List;

/** Изменяемая доля одного рыцаря только на время поиска. Повторные экземпляры учитываются отдельно. */
final class Share {
    private final Unit knight;
    private final KnightTask task;
    private final int[] original = new int[Bonus.values().length];
    private final int[] assigned = new int[Bonus.values().length];
    private int command;
    private int value;
    private int benefit;
    private int kept;

    Share(Unit knight, KnightTask task) {
        this.knight = knight;
        this.task = task;
        for (var item : knight.bonuses()) {
            original[item.ordinal()]++;
        }
    }

    UnitId id() {
        return knight.id();
    }

    KnightTask task() {
        return task;
    }

    int shields() {
        return assigned[Bonus.INVULNERABILITY.ordinal()];
    }

    int command() {
        return command;
    }

    int value() {
        return value;
    }

    int benefit() {
        return benefit;
    }

    int kept() {
        return kept;
    }

    void add(Bonus item) {
        if (++assigned[item.ordinal()] <= original[item.ordinal()]) {
            kept++;
        }
        command += item.command();
        value += item.value();
        benefit += task.benefit(item);
    }

    void remove(Bonus item) {
        if (assigned[item.ordinal()]-- <= original[item.ordinal()]) {
            kept--;
        }
        command -= item.command();
        value -= item.value();
        benefit -= task.benefit(item);
    }

    List<Bonus> items() {
        var items = new ArrayList<Bonus>();
        for (var item : Bonus.values()) {
            for (int count = assigned[item.ordinal()]; count > 0; count--) {
                items.add(item);
            }
        }
        return List.copyOf(items);
    }
}
