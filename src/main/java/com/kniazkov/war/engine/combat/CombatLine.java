package com.kniazkov.war.engine.combat;

import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.CombatOrder;
import com.kniazkov.war.rules.combat.CombatProtection;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Строй одной стороны. Спасённые рыцари выбывают из боя в порядке расходования защиты. */
final class CombatLine {
    private final List<Unit> active;
    private final List<UnitId> saved = new ArrayList<>();
    private final boolean ground;

    CombatLine(List<Unit> units, boolean ground) {
        active = new ArrayList<>(CombatOrder.initial(units, ground));
        this.ground = ground;
    }

    List<Unit> line() {
        var ordered = CombatOrder.current(active, ground);
        active.clear();
        active.addAll(ordered);
        return ordered;
    }

    Unit defeated() {
        var unit = active.removeFirst();
        if (CombatProtection.saves(unit, ground)) {
            saved.add(unit.id());
        }
        return unit;
    }

    void remove(List<Unit> fallen) {
        active.removeAll(fallen);
    }

    boolean empty() {
        return active.isEmpty();
    }

    List<UnitId> saved() {
        return List.copyOf(saved);
    }

    Set<UnitId> survivors() {
        var ids = active.stream().map(Unit::id).collect(Collectors.toSet());
        ids.addAll(saved);
        return Set.copyOf(ids);
    }
}
