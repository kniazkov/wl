package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Сохраняет порядок исходного стека при потерях, расходе бонусов и перемещении. */
final class BattlePlacement {
    private BattlePlacement() {
    }

    static List<Unit> remaining(List<Unit> original, List<Unit> paid, DuelQueue queue) {
        var lost = queue.dead().stream().map(item -> item.unit().id()).collect(Collectors.toSet());
        var active = new ArrayList<Unit>();
        for (var unit : original) {
            if (!lost.contains(unit.id())) {
                active.add(paid.stream().filter(item -> item.id().equals(unit.id())).findFirst().orElse(unit));
            }
        }
        // Ядро переставляет рыцаря после каждого расхода; при равной ценности важен
        // порядок, оставшийся именно после предыдущего расхода, а не постоянный номер.
        for (var saved : queue.saved()) {
            active.replaceAll(unit -> unit.id().equals(saved.id()) ? saved : unit);
            active.sort(StackOrder.INSTANCE);
        }
        return List.copyOf(active);
    }

    static List<Unit> without(List<Unit> units, Set<UnitId> ids) {
        return units.stream().filter(unit -> !ids.contains(unit.id())).toList();
    }

    static List<PlacedFighter> survivors(ContinuationBoard board, Set<UnitId> participants) {
        return board.positions().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey(Cell.ROW_ORDER))
                .flatMap(entry -> entry.getValue().stream().filter(unit -> participants.contains(unit.id()))
                        .map(unit -> new PlacedFighter(unit, entry.getKey()))).toList();
    }
}
