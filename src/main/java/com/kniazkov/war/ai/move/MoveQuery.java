package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import java.util.Set;

/**
 * Проверяемое небоевое перемещение одного хода.
 * @param position условная позиция
 * @param origin исходный стек
 * @param members исходные ссылки бойцов
 * @param target нехостильная цель
 * @param excluded уже занятые ресурсы
 */
public record MoveQuery(PresumedPosition position, Cell origin, Set<FighterRef> members, Cell target,
                        Set<FighterRef> excluded) {
    /** Фиксирует участников и ограничения текущей ветви. */
    public MoveQuery {
        members = Set.copyOf(members);
        excluded = Set.copyOf(excluded);
    }
}
