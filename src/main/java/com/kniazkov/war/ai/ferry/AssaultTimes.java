package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.Computation;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/** Общая граница поиска сроков; альтернативы транспорта сравниваются для каждой цели отдельно. */
final class AssaultTimes {
    private final AssaultTimesQuery query;
    private final FleetBoard board;

    AssaultTimes(AssaultTimesQuery query) {
        this.query = query;
        board = new FleetBoard(query.view());
    }

    Map<Cell, OptionalInt> analyze() {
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
        var resolved = new HashMap<Cell, OptionalInt>();
        valid.forEach((target, canonical) -> result.put(target, resolved.computeIfAbsent(canonical,
                cell -> time(origin, cell, direct.get(cell), onlySelf))));
        return Map.copyOf(result);
    }

    private OptionalInt time(Cell origin, Cell target, OptionalInt direct, boolean onlySelf) {
        Computation.checkpoint();
        if (onlySelf || direct.orElse(-1) == 0) {
            return direct;
        }
        var alternatives = AssaultPass.alternatives(query.at(target), board, origin, target, Optional.empty()).time();
        if (direct.isEmpty()) {
            return alternatives;
        }
        return alternatives.isPresent() && alternatives.getAsInt() < direct.getAsInt() ? alternatives : direct;
    }
}
