package com.kniazkov.war.ai.route;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import java.util.List;
import java.util.Set;

/**
 * Параметры P03 от лица одной стороны. Состав будет взят только из её осмотра.
 * @param view факты графа позиции
 * @param origin место своего стека
 * @param target цель
 * @param members номера выбранных воинов
 * @param previous прежний путь при продолжении своего приказа
 */
public record RouteQuery(Inspection view, Cell origin, Cell target, Set<UnitId> members, List<Cell> previous) {
    /** Фиксирует параметры запроса. */
    public RouteQuery {
        members = Set.copyOf(members);
        previous = List.copyOf(previous);
    }
}
