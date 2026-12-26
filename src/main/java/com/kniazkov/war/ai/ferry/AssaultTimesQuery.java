package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import java.util.Set;

/**
 * Сроки P07 без маршрутов для одного состава и множества независимых целей.
 * @param view сведения одной стороны
 * @param origin исходное место
 * @param members участники
 * @param targets цели, включая любую клетку замка
 * @param moment начальное состояние очков
 * @param excluded недоступные носители
 */
public record AssaultTimesQuery(Inspection view, Cell origin, Set<UnitId> members, Set<Cell> targets,
                                AssaultQuery.Moment moment, Set<UnitId> excluded) {
    /** Фиксирует состав, цели и ограничения. */
    public AssaultTimesQuery {
        members = Set.copyOf(members);
        targets = Set.copyOf(targets);
        excluded = Set.copyOf(excluded);
    }

    AssaultQuery at(Cell target) {
        return new AssaultQuery(view, origin, members, target, moment, excluded);
    }
}
