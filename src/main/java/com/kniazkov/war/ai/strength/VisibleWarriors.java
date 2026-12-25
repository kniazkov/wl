package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.core.view.OwnUnitView;
import com.kniazkov.war.core.view.StackMarker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Модель собственных или открыто видимых чужих воинов для общей оценки полного хода. */
final class VisibleWarriors {
    private final Map<Cell, OwnStackView> stacks;
    private final Map<UnitId, OwnUnitView> units;
    private final Map<UnitId, FighterRef> references;

    VisibleWarriors(Inspection view, Side side) {
        var builder = new Builder();
        for (var marker : view.stackMarkers().stream().filter(item -> item.owner() == side)
                .sorted((a, b) -> Cell.ROW_ORDER.compare(a.origin(), b.origin())).toList()) {
            if (side == view.observer()) {
                builder.own(view.ownStack(marker.origin()).orElseThrow());
            } else {
                builder.visible(view, marker, side);
            }
        }
        stacks = Map.copyOf(builder.stacks);
        units = Map.copyOf(builder.units);
        references = Map.copyOf(builder.references);
    }

    List<Cell> cells() {
        return stacks.keySet().stream().sorted(Cell.ROW_ORDER).toList();
    }

    Optional<OwnStackView> stack(Cell cell) {
        return Optional.ofNullable(stacks.get(cell));
    }

    Optional<OwnUnitView> unit(UnitId id) {
        return Optional.ofNullable(units.get(id));
    }

    FighterRef reference(UnitId id) {
        return references.get(id);
    }

    private static final class Builder {
        private final Map<Cell, OwnStackView> stacks = new HashMap<>();
        private final Map<UnitId, OwnUnitView> units = new HashMap<>();
        private final Map<UnitId, FighterRef> references = new HashMap<>();
        private long next = 1;

        void own(OwnStackView stack) {
            for (var unit : stack.units()) {
                references.put(unit.id(), new FighterRef.Own(unit.id()));
            }
            add(stack.cell(), stack.units());
        }

        void visible(Inspection view, StackMarker marker, Side side) {
            var cell = marker.origin();
            var types = marker.garrison() ? view.castle(cell).orElseThrow().garrison()
                    : view.stack(cell).orElseThrow().types();
            var model = new ArrayList<Unit>();
            for (int slot = 0; slot < types.size(); slot++) {
                var type = types.get(slot);
                // Локальные номера служат лишь для общих правил движения. Силу, благословения,
                // бонусы и остатки движения противника по этим номерам узнать невозможно.
                var unit = new Unit(new UnitId(next++), type, side);
                model.add(unit);
                references.put(unit.id(), new FighterRef.Visible(cell, slot, type));
            }
            add(cell, model);
        }

        private void add(Cell cell, List<Unit> members) {
            stacks.put(cell, new OwnStackView(cell, members, List.of()));
            for (var unit : members) {
                units.put(unit.id(), new OwnUnitView(unit, cell, Optional.empty()));
            }
        }
    }
}
