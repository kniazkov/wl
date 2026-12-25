package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import java.util.Set;

/**
 * Запрос P05/P06 о переброске своего рыцаря.
 * @param view сведения владельца
 * @param knight рыцарь, которому нужна перевозка
 * @param carrier нынешний носитель или сам рыцарь при самостоятельном движении
 * @param target конечная цель
 * @param departureRound начало перевозки: этот или следующий раунд
 * @param excluded уже зарезервированные носители
 */
public record KnightJourney(Inspection view, UnitId knight, UnitId carrier, Cell target, int departureRound,
                            Set<UnitId> excluded) {
    /** Фиксирует ограничения и срок начала переброски. */
    public KnightJourney {
        excluded = Set.copyOf(excluded);
        if (departureRound < 0 || departureRound > 1) {
            throw new IllegalArgumentException("Начало переброски допустимо в этом или следующем раунде");
        }
    }
}
