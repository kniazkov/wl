package com.kniazkov.war.ai.battle;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Воин в результате, без вымышленных постоянных номеров противника.
 * @param fighter известный номер или видимый значок
 * @param owner владелец
 * @param type видимый тип
 * @param cell место уцелевшего или потери
 * @param strength известная сила или оценка по базовому типу
 * @param movement известный остаток очков, если не скрыт и не зависит от неизвестного пути P09
 * @param bonuses собственные оставшиеся бонусы, для противника неизвестны
 */
public record ObservedFighter(FighterRef fighter, Owner owner, UnitType type, Cell cell, int strength,
                              OptionalInt movement, Optional<List<Bonus>> bonuses) {
    /** Фиксирует раскрытую часть инвентаря. */
    public ObservedFighter {
        bonuses = bonuses.map(List::copyOf);
    }
}
