package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import java.util.Set;

/**
 * Путь подкрепления в дружественный гарнизон, без оплаты штурма.
 * @param view неизменяемые доступные сведения о владельце
 * @param origin исходное место группы
 * @param members выбранные воины
 * @param target дружественный замок
 * @param moment начало отсчёта, как в P07
 * @param excluded недоступные носители
 */
public record ArrivalQuery(Inspection view, Cell origin, Set<UnitId> members, Cell target,
                           AssaultQuery.Moment moment, Set<UnitId> excluded) {
    /** Сохраняет состав и ограничения. */
    public ArrivalQuery {
        members = Set.copyOf(members);
        excluded = Set.copyOf(excluded);
    }

    AssaultQuery route() {
        return new AssaultQuery(view, origin, members, target, moment, excluded);
    }
}
