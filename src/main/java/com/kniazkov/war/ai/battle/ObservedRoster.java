package com.kniazkov.war.ai.battle;

import com.kniazkov.war.ai.defense.Garrison;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.StackMarker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/** Единственное соответствие между локальными номерами модели и доступными ссылками. */
final class ObservedRoster {
    private final Map<Cell, List<Unit>> stacks = new HashMap<>();
    private final Map<UnitId, FighterRef> references = new HashMap<>();
    private final Map<FighterRef, Unit> fighters = new HashMap<>();
    private final Set<UnitId> moved = new HashSet<>();
    private long next = 1;

    ObservedRoster(Inspection facts, Optional<Garrison> garrison, int round) {
        for (var cell : facts.ownStackCells()) {
            var units = facts.ownStack(cell).orElseThrow().units();
            units.forEach(unit -> add(new FighterRef.Own(unit.id()), unit));
            stacks.put(cell, units);
        }
        facts.stackMarkers().stream().filter(marker -> marker.owner() != facts.observer())
                .forEach(marker -> visible(facts, marker));
        garrison.ifPresent(value -> reinforce(value, round));
    }

    private void visible(Inspection facts, StackMarker marker) {
        var cell = marker.origin();
        var types = marker.garrison() ? facts.castle(cell).orElseThrow().garrison()
                : facts.stack(cell).orElseThrow().types();
        var units = new ArrayList<Unit>();
        for (int i = 0; i < types.size(); i++) {
            var type = types.get(i);
            while (references.containsKey(new UnitId(next))) {
                next++;
            }
            var unit = new Unit(new UnitId(next++), type, marker.owner());
            add(new FighterRef.Visible(cell, i, type), unit);
            units.add(unit);
        }
        stacks.put(cell, List.copyOf(units));
    }

    private void add(FighterRef reference, Unit unit) {
        references.put(unit.id(), reference);
        fighters.put(reference, unit);
    }

    private void reinforce(Garrison garrison, int round) {
        var cell = garrison.deadline().castle();
        var residents = units(cell);
        var owner = residents.isEmpty() ? Optional.empty() : Optional.of(residents.getFirst().owner());
        var defenders = garrison.defenders().stream().map(defender -> {
            var unit = fighter(defender.fighter());
            if (unit.type() != defender.type() || unit.strength() != defender.strength()
                    || owner.filter(value -> unit.owner() != value).isPresent()) {
                throw new IllegalArgumentException("Гарнизон не соответствует доступным бойцам");
            }
            if (!residents.contains(unit) || garrison.deadline().attack().round() != round) {
                moved.add(unit.id());
            }
            return unit;
        }).toList();
        stacks.replaceAll((key, units) -> units.stream().filter(unit -> !defenders.contains(unit)).toList());
        stacks.put(cell, defenders);
    }

    List<Unit> units(Cell cell) {
        return stacks.getOrDefault(cell, List.of());
    }

    Unit fighter(FighterRef reference) {
        var unit = fighters.get(reference);
        if (unit == null) {
            throw new IllegalArgumentException("Боец отсутствует в исходном снимке");
        }
        return unit;
    }

    FighterRef reference(UnitId id) {
        return references.get(id);
    }

    ObservedFighter observed(Unit unit, Cell cell) {
        var reference = reference(unit.id());
        boolean own = reference instanceof FighterRef.Own;
        // Для прибывшего по P09 или будущего раунда известен состав, но не фактический остаток.
        return new ObservedFighter(reference, unit.owner(), unit.type(), cell, unit.strength(),
                own && !moved.contains(unit.id()) ? OptionalInt.of(unit.remainingMovement()) : OptionalInt.empty(),
                own ? Optional.of(unit.bonuses()) : Optional.empty());
    }
}
