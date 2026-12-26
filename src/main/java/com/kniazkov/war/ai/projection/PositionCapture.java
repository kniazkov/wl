package com.kniazkov.war.ai.projection;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.StackMarker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/** Отделяет общеизвестную часть графа от закрытых для предполагаемого игрока сведений. */
final class PositionCapture {
    private final Inspection view;
    private final Side actor;
    private final Map<UnitId, FighterRef> identities = new HashMap<>();
    private final Map<Cell, List<PresumedFighter>> stacks = new HashMap<>();
    private long next = 1;

    private PositionCapture(Inspection view, Side actor) {
        this.view = view;
        this.actor = actor;
    }

    static PresumedPosition from(PositionGraph graph, Side actor) {
        var capture = new PositionCapture(graph.facts(), actor);
        var castles = capture.castles();
        if (graph.key().spectator() || actor == graph.key().observer()
                || castles.values().stream().noneMatch(town -> town.owner() == actor)) {
            throw new IllegalArgumentException("Нужен действующий соперник и сведения одного наблюдателя");
        }
        capture.view.stackMarkers().stream().sorted(Comparator.comparing(StackMarker::origin, Cell.ROW_ORDER))
                .forEach(capture::stack);
        var sites = new PresumedSites(Set.copyOf(capture.view.bagCells()),
                Set.copyOf(capture.view.guardedRuinsCells()));
        return new PresumedPosition(graph.key().observer(), actor, graph.round(), capture.view.map(), castles,
                new PresumedRoster(capture.identities, capture.stacks), sites);
    }

    private Map<Cell, PresumedCastle> castles() {
        var result = new HashMap<Cell, PresumedCastle>();
        for (var object : view.map().objects(MapObject.Type.CASTLE)) {
            var site = object.origin();
            var owner = view.ownerAt(site).orElseThrow();
            var town = owner == view.observer() ? ownTown(site, owner) : otherTown(site);
            result.put(site, town);
        }
        return Map.copyOf(result);
    }

    private PresumedCastle ownTown(Cell cell, Owner owner) {
        var town = view.ownCastle(cell).orElseThrow();
        // Владелец-наблюдатель знает свой налог, но соперник мог никогда не владеть этим городом.
        return new PresumedCastle(cell, owner, town.fortification(), town.products(), OptionalInt.empty(),
                Optional.empty());
    }

    private PresumedCastle otherTown(Cell cell) {
        var town = view.castle(cell).orElseThrow();
        // Если налог города известен наблюдателю и город принадлежит отвечающему, его знает и владелец.
        var tax = town.owner() == actor ? town.knownTax() : OptionalInt.empty();
        Optional<Optional<ProductionOrder>> order = town.owner() == Owner.NEUTRAL
                ? Optional.of(Optional.empty()) : Optional.empty();
        return new PresumedCastle(cell, town.owner(), town.fortification(), town.products(), tax, order);
    }

    private void stack(StackMarker marker) {
        var cell = marker.origin();
        var group = new ArrayList<PresumedFighter>();
        if (marker.owner() == view.observer()) {
            // Среди одинаковых типов порядок по личной силе или бонусам мог бы раскрыть скрытые сведения.
            var units = view.ownStack(cell).orElseThrow().units().stream()
                    .sorted(Comparator.comparingInt((Unit unit) -> unit.type().battleOrder()).thenComparing(Unit::id))
                    .toList();
            units.forEach(unit -> group.add(model(new FighterRef.Own(unit.id()), cell, unit.type(), marker.owner())));
        } else {
            var types = marker.garrison() ? view.castle(cell).orElseThrow().garrison()
                    : view.stack(cell).orElseThrow().types();
            for (int slot = 0; slot < types.size(); slot++) {
                var type = types.get(slot);
                group.add(model(new FighterRef.Visible(cell, slot, type), cell, type, marker.owner()));
            }
        }
        stacks.put(cell, List.copyOf(group));
    }

    private PresumedFighter model(FighterRef ref, Cell cell, UnitType type, Owner owner) {
        // Нумерация не зависит от реально выданных номеров противника.
        var id = new UnitId(next++);
        identities.put(id, ref);
        return new PresumedFighter(ref, cell, new Unit(id, type, owner), FighterKnowledge.UNKNOWN);
    }
}
