package com.kniazkov.war.ai.economy;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.rules.movement.StackSupport;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

/** Изменяемая только внутри одной условной ветви расстановка известных и будущих воинов. */
final class CalendarForces {
    private final Map<FighterId, CalendarFighter> members = new LinkedHashMap<>();
    private final Map<Cell, Set<FighterId>> sites = new HashMap<>();

    CalendarForces(Inspection facts) {
        for (var marker : facts.stackMarkers()) {
            var cell = marker.origin();
            if (marker.owner() == facts.observer()) {
                facts.ownStack(cell).orElseThrow().units().forEach(unit -> put(new CalendarFighter(
                        new FighterId.Known(new FighterRef.Own(unit.id())), unit.type(), unit.owner(), cell,
                        Optional.of(unit.bonuses()))));
            } else {
                var types = marker.garrison() ? facts.castle(cell).orElseThrow().garrison()
                        : facts.stack(cell).orElseThrow().types();
                visible(marker.owner(), cell, types);
            }
        }
    }

    CalendarForces(CalendarForces previous) {
        previous.members.values().forEach(this::put);
    }

    private void visible(Owner owner, Cell cell, List<UnitType> types) {
        for (int index = 0; index < types.size(); index++) {
            var type = types.get(index);
            put(new CalendarFighter(new FighterId.Known(new FighterRef.Visible(cell, index, type)),
                    type, owner, cell, Optional.empty()));
        }
    }

    void put(CalendarFighter fighter) {
        var former = members.put(fighter.id(), fighter);
        if (former != null && !former.cell().equals(fighter.cell())) {
            leave(former);
        }
        sites.computeIfAbsent(fighter.cell(), ignored -> new LinkedHashSet<>()).add(fighter.id());
    }

    CalendarFighter require(FighterId id) {
        var fighter = members.get(id);
        if (fighter == null) {
            throw new IllegalArgumentException("Боец уже выбыл или ещё не размещён: " + id);
        }
        return fighter;
    }

    void add(FighterId id, UnitType type, Side side, Cell cell) {
        if (members.containsKey(id)) {
            throw new IllegalArgumentException("Повторное размещение " + id);
        }
        put(new CalendarFighter(id, type, side, cell, Optional.of(List.of())));
    }

    void remove(FighterId id) {
        leave(require(id));
        members.remove(id);
    }

    void eliminate(Side side) {
        owned(side).forEach(fighter -> remove(fighter.id()));
    }

    private void leave(CalendarFighter fighter) {
        var ids = sites.get(fighter.cell());
        ids.remove(fighter.id());
        if (ids.isEmpty()) {
            sites.remove(fighter.cell());
        }
    }

    List<CalendarFighter> at(Cell cell) {
        return sites.getOrDefault(cell, Set.of()).stream().map(members::get).toList();
    }

    List<CalendarFighter> owned(Side side) {
        return members.values().stream().filter(fighter -> fighter.owner() == side).toList();
    }

    long wages(Side side) {
        return owned(side).stream().mapToLong(fighter -> fighter.type().salary()).sum();
    }

    static List<CalendarFighter> unsupported(WorldMap map, Cell cell, List<CalendarFighter> fighters) {
        // Локальные номера нужны только общим правилам опоры; будущим воинам не выдаём номера партии.
        var models = IntStream.range(0, fighters.size()).mapToObj(index -> model(index, fighters.get(index))).toList();
        return StackSupport.INSTANCE.unsupported(map, UnitCatalog.V1, cell, models).stream()
                .map(unit -> fighters.get(Math.toIntExact(unit.id().value() - 1))).toList();
    }

    private static Unit model(int index, CalendarFighter fighter) {
        return new Unit(new UnitId(index + 1L), fighter.type(), fighter.owner())
                .withBonuses(fighter.bonuses().orElse(List.of()));
    }
}
