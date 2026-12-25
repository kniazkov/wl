package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.BattleLine;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/** Участники одного приказа. Состав сохраняется, пока план не проверен на новой позиции. */
record Company(Cell origin, List<Unit> units, Optional<MoveOrder> order, Set<UnitId> ids,
               MovementProfile profile, BattleLine attack) {
    Company {
        units = List.copyOf(units);
        ids = Set.copyOf(ids);
    }

    static Company of(Cell origin, List<Unit> units, Optional<MoveOrder> order) {
        var ids = units.stream().map(Unit::id).collect(Collectors.toSet());
        var profile = new TravelParty(UnitCatalog.V1, units).profile();
        return new Company(origin, units, order, ids, profile, BattleLine.own(units, OptionalInt.empty()));
    }

    int points() {
        var party = new TravelParty(UnitCatalog.V1, units);
        return party.available(party.initial());
    }

    int pace() {
        var party = new TravelParty(UnitCatalog.V1, units);
        return party.available(party.refill(List.of()));
    }

    boolean follows(Cell target) {
        return order.filter(route -> route.destination().equals(target)).isPresent();
    }

    FieldCommand command(Cell target) {
        if (follows(target) && order.orElseThrow().goal().pursued().isEmpty()) {
            return new FieldCommand.Continue(units.getFirst().id());
        }
        return new FieldCommand.MoveTo(ids, target);
    }
}
