package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Собирает ударный отряд в своём замке. До отправки первого подкрепления проверяет пути остальных. */
final class Assembly {
    private static final int LIMIT = 6;
    private final Position position;
    private final Company base;
    private final int room;
    private final Map<UnitId, Company> donors = new LinkedHashMap<>();

    Assembly(Position position, Company base, List<Company> sources) {
        this.position = position;
        this.base = base;
        room = UnitStack.CASTLE_LIMIT - position.troops(base.origin()).size();
        for (var group : sources) {
            if (available(group)) {
                for (var unit : group.units()) {
                    donors.putIfAbsent(unit.id(), group);
                }
            }
        }
    }

    private boolean available(Company group) {
        var cell = group.origin();
        return !cell.equals(base.origin()) && position.view.map().hasGround(cell)
                && (group.order().isEmpty() || group.follows(base.origin()));
    }

    Optional<Plan> plan() {
        var pool = new ArrayList<Unit>();
        for (var id : donors.keySet()) {
            pool.add(position.view.ownUnit(id).orElseThrow().unit());
        }
        pool.sort(Comparator.comparingInt(Unit::strength).reversed());
        while (!pool.isEmpty()) {
            var chosen = strongest(pool);
            var dispatch = split(chosen);
            if (dispatch.isEmpty() || singleSource(dispatch, chosen)) {
                return Optional.empty();
            }
            var moves = new ArrayList<March>();
            for (var entry : dispatch.entrySet()) {
                var source = entry.getKey();
                var march = approach(source, entry.getValue());
                if (march.isEmpty()) {
                    pool.removeIf(unit -> source.ids().contains(unit.id()));
                    break;
                }
                moves.add(march.orElseThrow());
            }
            if (moves.size() == dispatch.size()) {
                return Optional.of(assemble(chosen, moves));
            }
        }
        return Optional.empty();
    }

    private Map<Company, List<Unit>> split(List<Unit> chosen) {
        var result = new LinkedHashMap<Company, List<Unit>>();
        for (var troop : chosen) {
            if (!base.ids().contains(troop.id())) {
                result.computeIfAbsent(donors.get(troop.id()), key -> new ArrayList<>()).add(troop);
            }
        }
        return result;
    }

    private boolean singleSource(Map<Company, List<Unit>> groups, List<Unit> chosen) {
        return groups.size() == 1 && chosen.stream().noneMatch(unit -> base.ids().contains(unit.id()));
    }

    private List<Unit> strongest(List<Unit> pool) {
        var army = new ArrayList<>(base.units());
        army.addAll(pool.subList(0, Math.min(pool.size(), room)));
        army.sort(Comparator.comparingInt(Unit::strength).reversed());
        return army.stream().limit(UnitStack.FIELD_LIMIT).toList();
    }

    private Optional<March> approach(Company group, List<Unit> troops) {
        if (group.order().isPresent() && troops.size() != group.units().size()) {
            return Optional.empty();
        }
        var support = Company.of(group.origin(), troops, group.order());
        var routes = position.routes.within(group.origin(), position.view.observer(), support.profile(),
                troops.size(), support.pace(), LIMIT);
        return routes.stream().filter(route -> route.cell().equals(base.origin())).findFirst()
                .map(route -> new March(support, Math.ceilDiv(route.points(), support.pace())));
    }

    private Plan assemble(List<Unit> army, List<March> moves) {
        var first = moves.stream().filter(move -> move.group().order().isPresent()).findFirst()
                .orElseGet(() -> moves.stream().max(Comparator.comparingInt(March::turns)).orElseThrow());
        // Резервируем всех участников, но отправляем только одну группу за ход.
        int duration = moves.stream().mapToInt(March::turns).sum();
        return new Plan(Company.of(base.origin(), army, Optional.empty()), first.group(), duration);
    }

    record Plan(Company force, Company first, int turns) {
    }

    private record March(Company group, int turns) {
    }
}
