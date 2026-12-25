package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent.Walk;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.StackMarker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Видимые типы войск в порядке строя. Шаги показа меняют только составы на экране. */
final class MapStacks {
    private final Inspection view;
    private final Map<Cell, List<UnitType>> formations = new HashMap<>();
    private Map<Cell, StackMarker> moving;

    MapStacks(Inspection view) {
        this.view = view;
    }

    Side observer() {
        return view.observer();
    }

    Iterable<StackMarker> markers() {
        return moving == null ? view.stackMarkers() : moving.values();
    }

    UnitType leader(StackMarker marker) {
        return formation(marker).getLast();
    }

    private List<UnitType> formation(StackMarker marker) {
        return formations.computeIfAbsent(marker.origin(), cell -> {
            if (marker.owner() == view.observer()) {
                return view.ownStack(cell).orElseThrow().units().stream().map(Unit::type).toList();
            }
            if (marker.garrison()) {
                return view.castle(cell).orElseThrow().garrison();
            }
            return view.stack(cell).orElseThrow().types();
        });
    }

    void step(Walk walk, Cell from, Cell to) {
        if (moving == null) {
            moving = new HashMap<>();
            view.stackMarkers().forEach(marker -> moving.put(marker.origin(), marker));
        }
        var source = origin(from);
        var target = origin(to);
        var remaining = new ArrayList<>(formation(moving.get(source)));
        for (var type : walk.units()) {
            remaining.remove(type);
        }
        place(source, walk.side(), remaining);
        var arrivals = new ArrayList<>(walk.units());
        if (moving.containsKey(target)) {
            arrivals.addAll(formation(moving.get(target)));
            arrivals.sort(Comparator.comparingInt(UnitType::battleOrder));
        }
        place(target, walk.side(), arrivals);
    }

    private Cell origin(Cell cell) {
        return view.map().objectAt(cell).map(MapObject::origin).orElse(cell);
    }

    private void place(Cell cell, Side side, List<UnitType> types) {
        if (types.isEmpty()) {
            moving.remove(cell);
            formations.remove(cell);
        } else {
            boolean castle = view.map().objectAt(cell).filter(site -> site.type() == MapObject.Type.CASTLE).isPresent();
            moving.put(cell, new StackMarker(cell, side, types.size(), castle));
            formations.put(cell, types);
        }
    }
}
