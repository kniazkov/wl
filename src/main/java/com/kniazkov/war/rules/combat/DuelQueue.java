package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.movement.StackSupport;
import java.util.ArrayList;
import java.util.List;

/** Неизменяемая очередь одной стороны с конкретными выбывшими и спасёнными воинами. */
record DuelQueue(List<Unit> active, List<Unit> saved, List<Casualty> dead) {
    DuelQueue {
        active = List.copyOf(active);
        saved = List.copyOf(saved);
        dead = List.copyOf(dead);
    }

    static DuelQueue start(List<Unit> units, boolean ground) {
        return new DuelQueue(CombatOrder.initial(units, ground), List.of(), List.of());
    }

    DuelQueue ordered(boolean ground) {
        return new DuelQueue(CombatOrder.current(active, ground), saved, dead);
    }

    DuelQueue defeated(BattleScenario scenario) {
        var fighter = active.getFirst();
        var rest = new ArrayList<>(active.subList(1, active.size()));
        var survivors = new ArrayList<>(saved);
        var casualties = new ArrayList<>(dead);
        if (CombatProtection.saves(fighter, scenario.ground())) {
            survivors.add(CombatProtection.consume(fighter));
        } else {
            casualties.add(new Casualty(fighter, scenario.target().cell()));
        }
        var next = new DuelQueue(rest, survivors, casualties);
        return scenario.ground() ? next : next.unsupported(scenario);
    }

    private DuelQueue unsupported(BattleScenario scenario) {
        var remaining = CombatOrder.current(active, false);
        var fallen = StackSupport.INSTANCE.unsupported(scenario.board().map(), scenario.board().catalog(),
                scenario.target().cell(), remaining);
        var casualties = new ArrayList<>(dead);
        fallen.forEach(unit -> casualties.add(new Casualty(unit, scenario.target().cell())));
        return new DuelQueue(remaining.stream().filter(unit -> !fallen.contains(unit)).toList(), saved, casualties);
    }

    List<Unit> survivors() {
        var units = new ArrayList<>(active);
        units.addAll(saved);
        return List.copyOf(units);
    }

    boolean empty() {
        return active.isEmpty();
    }
}
