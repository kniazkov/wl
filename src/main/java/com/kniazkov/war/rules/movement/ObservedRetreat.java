package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.view.habit.HabitContext;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/** Общее консервативное доказательство видимого отказа от доступного нападения (P02). */
public final class ObservedRetreat {
    private ObservedRetreat() {
    }

    /**
     * Классифицирует первый действительно исполненный обычный шаг.
     * @param board открытая доска перед движением
     * @param side действующая сторона
     * @param origin место до шага
     * @param units исполнители приказа
     * @param firstStep фактически оплаченная первая клетка пути
     * @return контекст отступления лишь при публичном доказательстве возможности нападения
     */
    public static Optional<HabitContext> classify(RouteBoard board, Side side, Cell origin, List<Unit> units,
                                                   Cell firstStep) {
        if (!provesAttackPoints(board, origin, units, firstStep)) {
            return Optional.empty();
        }
        var threats = new HashSet<Cell>();
        for (var cell : board.neighbors(origin)) {
            var site = board.site(cell);
            if (board.map().hasGround(site) && board.hostile(site, side)) {
                threats.add(site);
            }
        }
        if (threats.isEmpty() || threats.stream().anyMatch(site -> board.adjacent(firstStep, site))) {
            return Optional.empty();
        }
        return Optional.of(threats.stream().anyMatch(board::castle) ? HabitContext.CASTLE : HabitContext.FIELD);
    }

    private static boolean provesAttackPoints(RouteBoard board, Cell origin, List<Unit> units, Cell firstStep) {
        // Обычный оплаченный шаг по суше без дороги доказывает наличие двух очков.
        // Перенос пассажира этого не доказывает; реальные скрытые MP нам не нужны.
        var map = board.map();
        return !units.isEmpty() && map.hasGround(origin) && map.hasGround(firstStep) && !map.hasRoad(firstStep)
                && units.stream().noneMatch(unit -> unit.type().canFly() || !unit.type().canJoinGarrison());
    }
}
