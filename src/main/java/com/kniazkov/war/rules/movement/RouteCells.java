package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;

/** Не зависящие от остатка очков правила прохода и предпочтений P03. */
record RouteCells(RouteGroup group, Cell target, boolean approach) {
    boolean passable(Cell next) {
        if (next.equals(target)) {
            return !approach;
        }
        var board = group.board();
        return !board.hostile(next, group.side()) && !board.guarded(next)
                && board.fits(next, group.units().size()) && board.supports(next, group.units());
    }

    int benefit(Cell cell) {
        var board = group.board();
        var object = board.map().objectAt(cell);
        if (object.isEmpty()) {
            return 0;
        }
        return switch (object.orElseThrow().type()) {
            case TEMPLE -> group.units().stream().anyMatch(unit ->
                    unit.strength() < 9 && !unit.temples().contains(cell)) ? 2 : 0;
            case LIBRARY -> group.knight() && !board.library(group.side()) ? 1 : 0;
            default -> 0;
        };
    }
}
