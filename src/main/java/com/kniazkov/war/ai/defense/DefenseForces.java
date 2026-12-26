package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.ArmyPerspective;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.function.Function;

/** Только видимые сведения: внутренние номера чужих значков наружу не передаются. */
final class DefenseForces {
    final Inspection view;
    private final Function<UnitId, FighterRef> references;
    private final Map<FighterRef, UnitId> ids = new HashMap<>();

    DefenseForces(PositionGraph graph, Side owner) {
        this(new ArmyPerspective(graph.facts(), owner));
    }

    private DefenseForces(ArmyPerspective perspective) {
        this(perspective, perspective::reference);
    }

    DefenseForces(PresumedPosition position, Side owner) {
        this(position.inspection(owner), id -> position.roster().reference(id).orElseThrow());
    }

    private DefenseForces(Inspection view, Function<UnitId, FighterRef> references) {
        this.view = view;
        this.references = references;
        for (var cell : view.ownStackCells()) {
            units(cell).forEach(unit -> ids.put(references.apply(unit.id()), unit.id()));
        }
    }

    List<Unit> units(Cell cell) {
        return view.ownStack(cell).stream().flatMap(stack -> stack.units().stream()).toList();
    }

    List<Defender> defenders(List<UnitId> ids) {
        return ids.stream().map(this::defender).toList();
    }

    Defender defender(UnitId id) {
        var unit = view.ownUnit(id).orElseThrow().unit();
        return new Defender(references.apply(id), unit.type(), unit.strength());
    }

    boolean valid(Reserve reserve) {
        return view.map().contains(reserve.origin()) && reserve.members().stream().allMatch(ids::containsKey)
                && units(reserve.origin()).stream().filter(unit -> unit.type().canJoinGarrison())
                .map(unit -> references.apply(unit.id())).collect(Collectors.toSet()).containsAll(reserve.members());
    }

    Set<UnitId> members(Reserve reserve) {
        if (!valid(reserve)) {
            throw new IllegalArgumentException("Резерв не соответствует известному составу");
        }
        return reserve.members().stream().map(ids::get).collect(Collectors.toUnmodifiableSet());
    }

    List<Reserve> reserves() {
        var result = new LinkedHashSet<Reserve>();
        for (var cell : view.ownStackCells()) {
            var troops = units(cell).stream().filter(unit -> unit.type().canJoinGarrison()).toList();
            groups(cell, troops, result);
        }
        return List.copyOf(result);
    }

    private void groups(Cell cell, List<Unit> troops, Set<Reserve> result) {
        // Однотипные одиночки сохраняют точную идентичность. Полные отряды
        // нужны для опоры, общей перевозки и быстрого заполнения гарнизона.
        for (var unit : troops) {
            result.add(new Reserve(cell, Set.of(references.apply(unit.id()))));
        }
        for (int first = 0; first < troops.size(); first += UnitStack.FIELD_LIMIT) {
            int end = Math.min(first + UnitStack.FIELD_LIMIT, troops.size());
            var group = new ArrayList<>(troops.subList(first, end));
            result.add(new Reserve(cell, group.stream().map(unit -> references.apply(unit.id()))
                    .collect(Collectors.toSet())));
        }
    }
}
