package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.ferry.AlternativePool;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.AssessmentProgress;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.turn.Computation;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

/** Собирает P07 по известным бойцам и замкам; одинаковые запросы одного стека не повторяются. */
final class ArmyTimings {
    private final Inspection facts;
    private final List<Castle> castles;
    private final Set<Side> sides;
    private final Optional<AlternativePool> pool;

    ArmyTimings(Inspection facts) {
        this(facts, Optional.empty());
    }

    ArmyTimings(Inspection facts, Optional<AlternativePool> pool) {
        this.facts = facts;
        this.pool = pool;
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
        return capture(halfLife, this::capture, AssessmentProgress.IGNORE);
    }

    ArmyStrengthInput capture(double halfLife, BiFunction<Side, IntConsumer, List<FighterTiming>> timing,
                              Consumer<AssessmentProgress> listener) {
        var progress = new TimingProgress(sides.size(), listener);
        var result = new ArrayList<FighterTiming>();
        for (var side : Side.values()) {
            Computation.checkpoint();
            if (sides.contains(side)) {
                progress.begin(facts.stackMarkers().stream().filter(marker -> marker.owner() == side)
                        .mapToInt(marker -> marker.size()).sum());
                result.addAll(timing.apply(side, progress::completed));
                progress.finish();
            }
        }
        return new ArmyStrengthInput(sides, result, halfLife);
    }

    List<FighterTiming> capture(Side side, IntConsumer progress) {
        var perspective = new ArmyPerspective(facts, side);
        return capture(perspective, perspective::reference, progress);
    }

    // Уже построенная условная перспектива не требует второго набора вымышленных номеров.
    ArmyStrengthInput projected(Function<UnitId, FighterRef> references) {
        return new ArmyStrengthInput(sides, capture(facts, references, ignored -> { }),
                ArmyStrengthInput.DEFAULT_HALF_LIFE);
    }

    private List<FighterTiming> capture(Inspection view, Function<UnitId, FighterRef> references,
                                        IntConsumer progress) {
        var targets = castles.stream().filter(castle -> castle.owner() != view.observer())
                .map(Castle::cell).collect(Collectors.toUnmodifiableSet());
        var routes = new ArmyRoutes(view, targets, pool);
        var result = new ArrayList<FighterTiming>();
        for (var cell : view.ownStackCells()) {
            for (var unit : view.ownStack(cell).orElseThrow().units()) {
                result.add(new FighterTiming(view.observer(), references.apply(unit.id()), cell, unit.strength(),
                        timings(view, cell, unit, routes)));
                progress.accept(result.size());
            }
        }
        return List.copyOf(result);
    }

    private List<TargetTiming> timings(Inspection view, Cell origin, Unit unit, ArmyRoutes routes) {
        return castles.stream().filter(castle -> castle.owner() != view.observer())
                .map(castle -> new TargetTiming(castle.cell(), castle.owner(),
                        routes.time(origin, unit, castle.cell())))
                .toList();
    }

    private record Castle(Cell cell, Side owner) {
    }

}
