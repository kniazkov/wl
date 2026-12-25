package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import java.util.Set;

/**
 * Запрос P04 на перевозку уже выбранного десанта.
 * @param view неизменяемые сведения своей стороны
 * @param carrier номер корабля, на котором находятся пассажиры
 * @param cargo номера перевозимых воинов
 * @param berth место окончания водного участка
 * @param bank место высадки или штурма с воды
 * @param departureRound самый ранний ход отправления: 0 сейчас, 1 после подготовки
 * @param excluded корабли, занятые другими рейсами
 */
public record FerryQuery(Inspection view, UnitId carrier, Set<UnitId> cargo, Cell berth, Cell bank,
                         int departureRound, Set<UnitId> excluded) {
    /** Фиксирует параметры расчёта, не назначая приказов. */
    public FerryQuery {
        cargo = Set.copyOf(cargo);
        excluded = Set.copyOf(excluded);
        if (departureRound < 0 || departureRound > 1) {
            throw new IllegalArgumentException("Подготовка рассчитана на один ход");
        }
    }
}
