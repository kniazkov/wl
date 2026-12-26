package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.Computation;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/** Общая граница поиска сроков; альтернативы транспорта сравниваются для каждой цели отдельно. */
final class AssaultTimes {
    private final AssaultTimesQuery query;
    private final FleetBoard board;

    AssaultTimes(AssaultTimesQuery query) {
        this(query, false);
    }

    AssaultTimes(AssaultTimesQuery query, boolean reuse) {
        this.query = query;
        board = new FleetBoard(query.view(), reuse);
    }

    Map<Cell, OptionalInt> analyze() {
        return analyze(Optional.empty());
    }

    Map<Cell, OptionalInt> analyze(Optional<AlternativePool> pool) {
        try {
            return calculate(pool);
        } finally {
            // В успешном расчёте все цели завершены; при сбое исполнитель сначала прерывает и ждёт работников.
            board.discardMemo();
        }
    }

    private Map<Cell, OptionalInt> calculate(Optional<AlternativePool> pool) {
        var valid = new HashMap<Cell, Cell>();
        var result = new HashMap<Cell, OptionalInt>();
        for (var target : query.targets()) {
            if (AssaultPass.valid(query.at(target), board)) {
                valid.put(target, board.site(target));
            } else {
                result.put(target, OptionalInt.empty());
            }
        }
        if (valid.isEmpty()) {
            return Map.copyOf(result);
        }
        var origin = board.site(query.origin());
        if (query.moment() == AssaultQuery.Moment.FULL_TURN) {
            board.refresh();
        }
        var selection = new TimedWalk.Selection(origin, query.members(), 0, query.excluded());
        var direct = TimedWalk.times(board, selection, Set.copyOf(valid.values()));
        // У одиночного рыцаря без носителя нет альтернативы прямому P07.
        boolean onlySelf = AssaultKnight.onlySelf(board, query.members());
        var canonical = valid.values().stream().distinct().toList();
        var resolved = resolve(origin, canonical, direct, onlySelf, pool);
        valid.forEach((target, site) -> result.put(target, resolved.get(site)));
        return Map.copyOf(result);
    }

    private Map<Cell, OptionalInt> resolve(Cell origin, List<Cell> targets, Map<Cell, OptionalInt> direct,
                                           boolean onlySelf, Optional<AlternativePool> pool) {
        var resolved = new HashMap<Cell, OptionalInt>();
        if (pool.filter(AlternativePool::parallel).isEmpty() || onlySelf || !hasTransport()) {
            for (var cell : targets) {
                resolved.put(cell, time(board, origin, cell, direct.get(cell), onlySelf));
            }
            return resolved;
        }
        var pending = targets.stream().filter(cell -> direct.get(cell).orElse(-1) != 0).toList();
        var values = pool.orElseThrow().calculate(pending,
                cell -> time(board.copy(), origin, cell, direct.get(cell), false));
        resolved.putAll(direct);
        for (int index = 0; index < pending.size(); index++) {
            resolved.put(pending.get(index), values.get(index));
        }
        return resolved;
    }

    private boolean hasTransport() {
        boolean knight = query.members().size() == 1
                && board.unit(query.members().iterator().next()).type().canCarryBonuses();
        return board.cells().stream().flatMap(cell -> board.units(cell).stream())
                .anyMatch(unit -> !unit.type().canJoinGarrison() || knight && unit.type().canFly());
    }

    private OptionalInt time(FleetBoard projection, Cell origin, Cell target, OptionalInt direct, boolean onlySelf) {
        Computation.checkpoint();
        if (onlySelf || direct.orElse(-1) == 0) {
            return direct;
        }
        var alternatives = AssaultPass.alternatives(query.at(target), projection, origin, target,
                Optional.empty()).time();
        if (direct.isEmpty()) {
            return alternatives;
        }
        return alternatives.isPresent() && alternatives.getAsInt() < direct.getAsInt() ? alternatives : direct;
    }
}
