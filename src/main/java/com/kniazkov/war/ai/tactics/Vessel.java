package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** На общей клетке пассажиры могут сменить корабль без нового приказа о посадке. */
record Vessel(Cell cell, Unit ship, List<Unit> passengers) {
    Vessel {
        passengers = List.copyOf(passengers);
    }

    static Optional<Vessel> at(Cell cell, List<Unit> stack) {
        var order = Comparator.comparingInt(Unit::remainingMovement).reversed().thenComparing(Unit::id);
        return stack.stream().filter(unit -> !unit.type().canJoinGarrison()).min(order)
                .map(ship -> new Vessel(cell, ship, stack.stream().filter(u -> u.type().canJoinGarrison()).toList()));
    }

    int points() {
        return ship.remainingMovement();
    }

    Set<UnitId> cargo() {
        return passengers.stream().map(Unit::id).collect(Collectors.toUnmodifiableSet());
    }

    FieldCommand sail(Cell to) {
        var group = new HashSet<>(cargo());
        group.add(ship.id());
        return new FieldCommand.MoveTo(group, to);
    }
}
