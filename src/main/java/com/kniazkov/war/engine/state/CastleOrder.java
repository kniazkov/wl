package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Порядок непрерывного владения замками. Первый замок каждой стороны служит стартовым.
 * Равенство списков учитывает очерёдность захватов даже в пределах одного раунда.
 *
 * @param bySide верхние левые клетки замков от самого давнего приобретения к последнему
 */
record CastleOrder(Map<Side, List<Cell>> bySide) {
    static final CastleOrder EMPTY = new CastleOrder(Map.of());

    CastleOrder {
        var frozen = new EnumMap<Side, List<Cell>>(Side.class);
        bySide.forEach((side, cells) -> {
            if (cells.isEmpty()) {
                throw new IllegalArgumentException("Пустой список замков стороны " + side);
            }
            frozen.put(side, List.copyOf(cells));
        });
        bySide = Map.copyOf(frozen);
    }

    List<Cell> of(Side side) {
        return bySide.getOrDefault(Objects.requireNonNull(side, "side"), List.of());
    }

    CastleOrder transfer(Cell origin, Owner previous, Owner next) {
        if (previous == next) {
            return this;
        }
        var updated = new EnumMap<Side, List<Cell>>(Side.class);
        updated.putAll(bySide);
        if (previous instanceof Side defender) {
            var remaining = new ArrayList<>(of(defender));
            if (!remaining.remove(origin)) {
                throw new IllegalStateException("Нет замка у прежнего владельца " + origin);
            }
            if (remaining.isEmpty()) {
                updated.remove(defender);
            } else {
                updated.put(defender, remaining);
            }
        }
        if (next instanceof Side winner) {
            var acquired = new ArrayList<>(of(winner));
            acquired.addLast(origin);
            updated.put(winner, acquired);
        }
        return new CastleOrder(updated);
    }

    void validate(PagedIndex<Cell, CastleState> castles) {
        var remaining = new HashMap<Cell, Side>();
        castles.entries().forEach(entry -> {
            if (entry.getValue().owner() instanceof Side side) {
                remaining.put(entry.getKey(), side);
            }
        });
        bySide.forEach((side, cells) -> {
            for (Cell origin : cells) {
                if (remaining.remove(origin) != side) {
                    throw new IllegalArgumentException("Чужой или повторный замок в порядке захвата " + origin);
                }
            }
        });
        if (!remaining.isEmpty()) {
            throw new IllegalArgumentException("Пропущены замки в порядке захвата " + remaining.keySet());
        }
    }
}
