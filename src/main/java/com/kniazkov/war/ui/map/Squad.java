package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent.Fight;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.core.view.OwnUnitView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Нижняя панель хранит номера воинов. После слияния в выделение попадают только прибывшие. */
final class Squad {
    private final Set<UnitId> chosen = new HashSet<>();
    private Cell cell;
    private List<Unit> shown = List.of();

    Squad(Cell start) {
        cell = start;
    }

    Cell cell() {
        return cell;
    }

    List<Unit> shown() {
        return shown;
    }

    Set<UnitId> members() {
        return Set.copyOf(chosen);
    }

    boolean selected() {
        return !chosen.isEmpty();
    }

    void clear() {
        chosen.clear();
        shown = List.of();
    }

    void look(Cell target) {
        clear();
        cell = target;
    }

    void choose(Cell target, List<Unit> units) {
        look(target);
        shown = List.copyOf(units);
        units.forEach(unit -> chosen.add(unit.id()));
    }

    void toggle(Unit unit) {
        if (!chosen.remove(unit.id())) {
            chosen.add(unit.id());
        }
    }

    List<OrderView> orders(Inspection view) {
        return view.ownOrders().stream()
                .filter(row -> row.order().members().stream().anyMatch(chosen::contains)).toList();
    }

    void after(Fight battle, Inspection before, MapState next) {
        if (battle.side() != before.observer()) {
            return;
        }
        var ids = members();
        look(battle.target());
        if (before.ruins(cell).filter(ruins -> ruins != RuinsInspectionView.TAKEN).isPresent()) {
            return;
        }
        var view = next.player().inspection();
        var survivors = ids.stream().map(view::ownUnit).flatMap(Optional::stream).map(OwnUnitView::cell).toList();
        if (survivors.isEmpty()) {
            return;
        }
        // Десант на суше важнее оставшегося на воде корабля.
        var site = survivors.contains(cell) ? cell : survivors.getFirst();
        choose(site, members(view.ownStack(site).orElseThrow(), ids));
        if (!next.canAct().test(members())) {
            clear();
        }
    }

    Optional<Cell> follow(Inspection view) {
        for (var entry : view.ownOrders()) {
            if (entry.order().goal().awaiting()) {
                var stack = view.ownStack(entry.origin()).orElseThrow();
                choose(stack.cell(), members(stack, entry.order().members()));
                return Optional.of(cell);
            }
        }
        var arrival = shown.stream().map(Unit::id).filter(chosen::contains)
                .map(view::ownUnit).flatMap(Optional::stream).map(OwnUnitView::cell).findFirst();
        if (arrival.isEmpty()) {
            clear();
            return Optional.empty();
        }
        var stack = view.ownStack(arrival.orElseThrow()).orElseThrow();
        boolean moved = !cell.equals(stack.cell());
        cell = stack.cell();
        var group = members(stack, chosen);
        chosen.retainAll(group.stream().map(Unit::id).toList());
        shown = stack.units().size() > 8 ? group : stack.units();
        return moved ? Optional.of(cell) : Optional.empty();
    }

    private List<Unit> members(OwnStackView stack, Set<UnitId> ids) {
        return stack.units().stream().filter(unit -> ids.contains(unit.id())).toList();
    }
}
