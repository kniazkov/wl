package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Проверяет совместимость состава с заданным в ветви прибытием или увольнением. */
final class CalendarMovement {
    private CalendarMovement() {
    }

    static CashFlow dismiss(CalendarWorld world, Side actor, CalendarAction.Dismiss action) {
        var selected = select(world, actor, action.fighters());
        remaining(world, selected);
        selected.forEach(unit -> world.forces.remove(unit.id()));
        return CashFlow.NONE;
    }

    static CashFlow move(CalendarWorld world, Side actor, CalendarAction.Move action) {
        var selected = select(world, actor, action.fighters());
        if (!world.map().contains(action.destination())) {
            throw new IllegalArgumentException("Место прибытия вне карты");
        }
        var target = world.site(action.destination());
        if (target.equals(selected.getFirst().cell())) {
            return CashFlow.NONE;
        }
        remaining(world, selected);
        arrival(world, actor, selected, target);
        selected.forEach(unit -> world.forces.put(unit.at(target)));
        return CashFlow.NONE;
    }

    private static List<CalendarFighter> select(CalendarWorld world, Side actor, Set<FighterId> fighters) {
        if (fighters.isEmpty() || fighters.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Недопустимое выделение");
        }
        var selected = fighters.stream().map(world.forces::require).toList();
        var cell = selected.getFirst().cell();
        if (selected.stream().anyMatch(unit -> unit.owner() != actor || !unit.cell().equals(cell))) {
            throw new IllegalArgumentException("Участники из разных стеков");
        }
        return selected;
    }

    private static void remaining(CalendarWorld world, List<CalendarFighter> selected) {
        var origin = selected.getFirst().cell();
        var left = world.forces.at(origin).stream().filter(unit -> !selected.contains(unit)).toList();
        if (!CalendarForces.unsupported(world.map(), origin, left).isEmpty()) {
            throw new IllegalStateException("Оставшиеся теряют опору");
        }
    }

    private static void arrival(CalendarWorld world, Side actor, List<CalendarFighter> selected, Cell target) {
        var group = new ArrayList<>(world.forces.at(target));
        group.addAll(selected);
        int limit = world.towns.containsKey(target) ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT;
        if (world.ownerAt(target).filter(owner -> owner != actor).isPresent() || group.size() > limit
                || group.stream().anyMatch(unit -> !unit.type().canJoinGarrison() && !world.map().waterway(target))
                || !CalendarForces.unsupported(world.map(), target, group).isEmpty()) {
            throw new IllegalStateException("Не хватает места или опоры на месте прибытия");
        }
    }
}
