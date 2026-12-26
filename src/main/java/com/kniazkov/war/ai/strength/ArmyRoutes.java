package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.ferry.AlternativePool;
import com.kniazkov.war.ai.ferry.AssaultPass;
import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.ferry.AssaultTimesQuery;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/** Сроки P07 одного снимка; для совместной опоры сравнивает законные выделения из текущего стека. */
final class ArmyRoutes {
    private final Inspection view;
    private final Set<Cell> targets;
    private final Optional<AlternativePool> pool;
    private final Map<MovementKey, Map<Cell, OptionalInt>> singles = new HashMap<>();
    private final Map<Set<UnitId>, Map<Cell, OptionalInt>> groups = new HashMap<>();

    ArmyRoutes(Inspection view, Set<Cell> targets, Optional<AlternativePool> pool) {
        this.view = view;
        this.targets = Set.copyOf(targets);
        this.pool = pool;
    }

    OptionalInt time(Cell origin, Unit unit, Cell target) {
        var key = new MovementKey(origin, unit.type(), unit.temples(), unit.bonuses(),
                unit.type().canCarryBonuses() ? Optional.of(unit.id()) : Optional.empty());
        var best = singles.computeIfAbsent(key, ignored -> calculate(origin, Set.of(unit.id()))).get(target);
        if (best.orElse(-1) == 0) {
            return best;
        }
        for (var selected : companions(origin, unit)) {
            var time = groups.computeIfAbsent(selected, ignored -> calculate(origin, selected)).get(target);
            best = earlier(best, time);
        }
        return best;
    }

    private Map<Cell, OptionalInt> calculate(Cell origin, Set<UnitId> selected) {
        var query = new AssaultTimesQuery(view, origin, selected, targets, AssaultQuery.Moment.FULL_TURN, Set.of());
        return pool.map(value -> AssaultPass.INSTANCE.times(query, value))
                .orElseGet(() -> AssaultPass.INSTANCE.times(query));
    }

    private Set<Set<UnitId>> companions(Cell cell, Unit unit) {
        var stack = view.ownStack(cell).orElseThrow().units();
        var result = new LinkedHashSet<Set<UnitId>>();
        boolean ship = stack.stream().anyMatch(member -> !member.type().canJoinGarrison());
        var flying = stack.stream().filter(member -> member.bonuses().contains(Bonus.FLIGHT)).toList();
        if (stack.size() <= UnitStack.FIELD_LIMIT && (!view.map().hasGround(cell) || ship || !flying.isEmpty())) {
            result.add(ids(stack));
        }
        if (ship && unit.type().canJoinGarrison()) {
            // Пассажир одного из полных стеков не может отплыть один, если остальные упадут в море.
            var cargo = stack.stream().filter(member -> member.type().canJoinGarrison()).toList();
            result.add(ids(cargo));
        }
        for (var knight : flying) {
            if (!unit.id().equals(knight.id())) {
                result.add(Set.of(unit.id(), knight.id()));
            }
        }
        result.remove(Set.of(unit.id()));
        return result;
    }

    private static Set<UnitId> ids(List<Unit> units) {
        return units.stream().map(Unit::id).collect(Collectors.toUnmodifiableSet());
    }

    private static OptionalInt earlier(OptionalInt a, OptionalInt b) {
        if (a.isEmpty()) {
            return b;
        }
        return b.isPresent() && b.getAsInt() < a.getAsInt() ? b : a;
    }

    private record MovementKey(Cell origin, UnitType type, Set<Cell> temples, List<Bonus> bonuses,
                               Optional<UnitId> knight) {
    }

}
