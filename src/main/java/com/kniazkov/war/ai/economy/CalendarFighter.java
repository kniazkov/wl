package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Optional;

/**
 * Конкретный участник расчёта жалования и размещения.
 * @param id известная или условная ссылка
 * @param type вид войск
 * @param owner владелец
 * @param cell место на карте
 * @param bonuses известные или явно полученные в модели бонусы; пустой Optional означает неизвестность
 */
public record CalendarFighter(FighterId id, UnitType type, Owner owner, Cell cell, Optional<List<Bonus>> bonuses) {
    /** Фиксирует раскрытые бонусы. */
    public CalendarFighter {
        bonuses = bonuses.map(List::copyOf);
    }

    CalendarFighter at(Cell target) {
        return new CalendarFighter(id, type, owner, target, bonuses);
    }
}
