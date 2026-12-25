package com.kniazkov.war.ai.turn;

import com.kniazkov.war.ai.distance.Coasts;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Выход из тупика, когда тыловые гарнизоны расходуют весь доход и на корабль не остаётся золота. */
final class FleetWages {
    private final Inspection view;
    private final Coasts coasts;
    private final List<Cell> enemies;

    FleetWages(Inspection view, Coasts coasts) {
        this.view = view;
        this.coasts = coasts;
        enemies = new ArrayList<>(view.enemyStackCells());
        for (var city : view.map().objects(MapObject.Type.CASTLE)) {
            if (view.castle(city.origin()).filter(town -> town.owner() instanceof Side).isPresent()) {
                enemies.add(city.origin());
            }
        }
    }

    Optional<Command> reduce(long missing) {
        var candidates = new ArrayList<List<Unit>>();
        for (var site : view.ownCastleCells()) {
            if (safe(site)) {
                view.ownStack(site).ifPresent(stack -> candidates.add(surplus(stack.units())));
            }
        }
        long saving = candidates.stream().flatMap(List::stream).mapToLong(unit -> unit.type().salary()).sum();
        if (saving < missing) {
            return Optional.empty();
        }
        return candidates.stream().filter(group -> !group.isEmpty()).max(Comparator.comparingInt(List::size))
                .map(group -> dismiss(group, missing));
    }

    private boolean safe(Cell site) {
        for (var enemy : enemies) {
            int dx = Math.abs(site.x() - enemy.x());
            int dy = Math.abs(site.y() - enemy.y());
            if (coasts.connected(site, enemy) || Math.max(dx, dy) <= 11) {
                return false;
            }
        }
        return true;
    }

    private List<Unit> surplus(List<Unit> units) {
        int keep = UnitStack.FIELD_LIMIT - 1;
        return units.stream()
                .filter(unit -> unit.type().productionTime().isPresent() && !unit.type().canFly())
                .filter(unit -> unit.strength() == unit.type().strength())
                .filter(unit -> view.ownUnit(unit.id()).orElseThrow().order().isEmpty())
                .sorted(Comparator.comparingInt(Unit::strength).thenComparing(Unit::id))
                .limit(Math.max(0, units.size() - keep)).toList();
    }

    private FieldCommand dismiss(List<Unit> troops, long missing) {
        Set<UnitId> ids = new HashSet<>();
        long saving = 0;
        for (var unit : troops) {
            ids.add(unit.id());
            saving += unit.type().salary();
            if (saving >= missing || ids.size() == UnitStack.FIELD_LIMIT) {
                break;
            }
        }
        return new FieldCommand.Dismiss(ids);
    }
}
