package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Подготавливает цели и составы P14 по открытой расстановке до вычисления маршрутов и боёв. */
public enum OffensiveCatalogPass implements Pass<PresumedPosition, OffensiveCatalog> {
    /** Перечисление без изменения позиции. */
    INSTANCE;

    /** Максимум структурных составов одного стека, независимо от числа целей. */
    public static final int GROUP_LIMIT = 1024;

    @Override
    public OffensiveCatalog analyze(PresumedPosition position) {
        if (!position.active().contains(position.actor())) {
            return new OffensiveCatalog(List.of(), List.of());
        }
        var stacks = position.roster().stacks().entrySet().stream()
                .filter(entry -> entry.getValue().getFirst().model().owner() == position.actor())
                .sorted(Map.Entry.comparingByKey(Cell.ROW_ORDER))
                .map(entry -> new GroupEnumeration(entry.getKey(), entry.getValue()).enumerate()).toList();
        return new OffensiveCatalog(targets(position), stacks);
    }

    private static List<OffensiveTarget> targets(PresumedPosition position) {
        Set<Cell> cells = new HashSet<>(position.castles().keySet());
        cells.addAll(position.roster().stacks().keySet());
        return cells.stream().filter(cell -> position.board().hostile(cell, position.actor()))
                .map(cell -> target(position, cell)).sorted(Comparator.comparing(OffensiveTarget::required).reversed()
                        .thenComparing(OffensiveTarget::cell, Cell.ROW_ORDER)).toList();
    }

    private static OffensiveTarget target(PresumedPosition position, Cell cell) {
        Owner owner = position.ownerAt(cell).orElseThrow();
        boolean castle = position.castles().containsKey(cell);
        boolean required = castle && (owner == position.observer() || lastCastle(position, owner));
        return new OffensiveTarget(cell, owner, castle, required);
    }

    private static boolean lastCastle(PresumedPosition position, Owner owner) {
        return owner instanceof Side && position.castles().values().stream()
                .filter(castle -> castle.owner() == owner).count() == 1;
    }
}
