package com.kniazkov.war.engine.combat;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Строй одной стороны. Спасённые рыцари выбывают из боя в порядке расходования защиты. */
final class CombatLine {
    private final List<Unit> active;
    private final List<UnitId> saved = new ArrayList<>();
    private final boolean ground;

    CombatLine(List<Unit> units, boolean ground) {
        active = new ArrayList<>(units);
        this.ground = ground;
        if (ground) {
            active.sort(Comparator.comparingInt(this::priority));
        }
    }

    private int priority(Unit unit) {
        if (!unit.type().canJoinGarrison()) {
            return 2;
        }
        return unit.bonuses().contains(Bonus.INVULNERABILITY) ? 1 : 0;
    }

    List<Unit> line() {
        if (!ground && needsCarrier()) {
            for (int i = active.size() - 1; i >= 0; i--) {
                if (active.get(i).type().canFly()) {
                    active.addLast(active.remove(i));
                    break;
                }
            }
        }
        return List.copyOf(active);
    }

    private boolean needsCarrier() {
        return active.stream().anyMatch(unit -> unit.type().canCarryBonuses())
                && active.stream().allMatch(unit -> unit.type().canJoinGarrison())
                && active.stream().noneMatch(unit -> unit.bonuses().contains(Bonus.FLIGHT));
    }

    Unit defeated() {
        var unit = active.removeFirst();
        if (ground && unit.bonuses().contains(Bonus.INVULNERABILITY)) {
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
