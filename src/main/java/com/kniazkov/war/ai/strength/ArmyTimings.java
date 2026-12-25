package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.view.Inspection;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Собирает P07 по известным бойцам и замкам; одинаковые запросы одного стека не повторяются. */
final class ArmyTimings {
    private final Inspection facts;
    private final List<Castle> castles;
    private final Set<Side> sides;

    ArmyTimings(Inspection facts) {
        this.facts = facts;
        castles = facts.map().objects(MapObject.Type.CASTLE).stream().map(MapObject::origin)
                .flatMap(cell -> facts.ownerAt(cell).stream().filter(Side.class::isInstance).map(Side.class::cast)
                        .map(owner -> new Castle(cell, owner))).toList();
        var active = EnumSet.of(facts.observer());
        castles.forEach(castle -> active.add(castle.owner()));
        facts.stackMarkers().forEach(marker -> {
            if (marker.owner() instanceof Side side) {
                active.add(side);
            }
        });
        sides = Set.copyOf(active);
    }

    ArmyStrengthInput capture(double halfLife) {
        var result = new ArrayList<FighterTiming>();
        for (var side : Side.values()) {
            if (sides.contains(side)) {
                result.addAll(capture(side));
            }
        }
        return new ArmyStrengthInput(sides, result, halfLife);
    }

    private List<FighterTiming> capture(Side side) {
        var perspective = new ArmyPerspective(facts, side);
        var routes = new ArmyRoutes(perspective);
        var result = new ArrayList<FighterTiming>();
        for (var cell : perspective.ownStackCells()) {
            for (var unit : perspective.ownStack(cell).orElseThrow().units()) {
                result.add(new FighterTiming(side, perspective.reference(unit.id()), cell, unit.strength(),
                        timings(perspective, cell, unit, routes)));
            }
        }
        return List.copyOf(result);
    }

    private List<TargetTiming> timings(ArmyPerspective view, Cell origin, Unit unit, ArmyRoutes routes) {
        return castles.stream().filter(castle -> castle.owner() != view.observer())
                .map(castle -> new TargetTiming(castle.cell(), castle.owner(),
                        routes.time(origin, unit, castle.cell())))
                .toList();
    }

    private record Castle(Cell cell, Side owner) {
    }

}
