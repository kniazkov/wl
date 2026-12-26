package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.Set;

/**
 * Структурно допустимый выбор из одного стека; наличие законного маршрута ещё не доказано.
 * @param origin каноническая исходная клетка
 * @param members исходные ссылки бойцов
 */
public record OffensiveGroup(Cell origin, Set<FighterRef> members) {
    /** Не допускает пустой состав или превышение вместимости полевого стека. */
    public OffensiveGroup {
        members = Set.copyOf(members);
        if (members.isEmpty() || members.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Размер наступательного отряда");
        }
    }
}
