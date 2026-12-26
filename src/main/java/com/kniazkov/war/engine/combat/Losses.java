package com.kniazkov.war.engine.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.engine.movement.Board;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.StackSupport;
import com.kniazkov.war.rules.combat.CombatProtection;
import java.util.List;

/** Гибель, расход «Неуязвимости» и немедленная проверка опоры. */
final class Losses {
    private Losses() {
    }

    static WorldState defeat(WorldState world, Unit unit, Cell battle) {
        if (!CombatProtection.saves(unit, world.map().hasGround(battle))) {
            return world.troops().removeCasualty(unit.id(), battle);
        }
        return world.withBonuses(unit.id(), CombatProtection.consume(unit).bonuses());
    }

    static WorldState check(WorldState world, Cell site) {
        return fall(world, site, unsupported(world, site, new Board(world).units(site)));
    }

    static List<Unit> unsupported(WorldState world, Cell site, List<Unit> line) {
        return StackSupport.INSTANCE.unsupported(world.map(), world.rules().units(), site, line);
    }

    static WorldState fall(WorldState world, Cell site, List<Unit> fallen) {
        var updated = world;
        for (var unit : fallen) {
            updated = updated.troops().removeCasualty(unit.id(), site);
        }
        return updated;
    }
}
