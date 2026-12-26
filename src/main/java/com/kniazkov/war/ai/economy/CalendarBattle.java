package com.kniazkov.war.ai.economy;

import com.kniazkov.war.ai.battle.ObservedFighter;
import com.kniazkov.war.ai.battle.ObservedOutcome;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.stream.Collectors;

/** Переносит конкретный результат P10, не пересчитывая бой и не усредняя число выживших. */
final class CalendarBattle {
    private CalendarBattle() {
    }

    static CashFlow apply(CalendarWorld world, CalendarAction.Battle action) {
        var outcome = action.outcome();
        for (var casualty : outcome.casualties()) {
            var known = known(world, casualty);
            world.forces.remove(known.id());
        }
        for (var survivor : outcome.survivors()) {
            var known = known(world, survivor);
            world.forces.put(new CalendarFighter(known.id(), known.type(), known.owner(),
                    world.site(survivor.cell()), survivor.bonuses()));
        }
        ownership(world, world.site(action.target()), outcome);
        outcome.eliminated().ifPresent(side -> {
            if (world.towns.values().stream().anyMatch(town -> town.owner() == side)) {
                throw new IllegalArgumentException("Сторона ещё владеет замком");
            }
            world.forces.eliminate(side);
        });
        return CashFlow.NONE;
    }

    static CashFlow losses(CalendarWorld world, CalendarAction.Losses action) {
        var fighters = action.fighters().stream().map(world.forces::require).toList();
        var sites = fighters.stream().map(CalendarFighter::cell).collect(Collectors.toSet());
        fighters.forEach(unit -> world.forces.remove(unit.id()));
        for (var cell : sites) {
            CalendarForces.unsupported(world.map(), cell, world.forces.at(cell))
                    .forEach(unit -> world.forces.remove(unit.id()));
        }
        return CashFlow.NONE;
    }

    private static void ownership(CalendarWorld world, Cell cell, ObservedOutcome outcome) {
        var town = world.towns.get(cell);
        if (town != null) {
            var owner = outcome.owner().orElseThrow();
            if (owner != town.owner()) {
                capture(world, cell, (Side) owner);
            }
        }
    }

    static CashFlow capture(CalendarWorld world, Cell castle, Side actor) {
        var cell = world.site(castle);
        if (world.forces.at(cell).stream().anyMatch(unit -> unit.owner() != actor)) {
            throw new IllegalArgumentException("Сначала нужно учесть защитников");
        }
        world.capture(cell, actor);
        return CashFlow.NONE;
    }

    private static CalendarFighter known(CalendarWorld world, ObservedFighter result) {
        var known = world.forces.require(new FighterId.Known(result.fighter()));
        if (known.owner() != result.owner() || known.type() != result.type()) {
            throw new IllegalArgumentException("Неверный участник ветви боя");
        }
        return known;
    }
}
