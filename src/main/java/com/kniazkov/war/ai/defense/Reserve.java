package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.Objects;
import java.util.Set;

/**
 * Конкретная группа существующих воинов, которую можно послать на подкрепление.
 * @param origin исходная клетка или гарнизон
 * @param members ссылки на видимые или собственные воины
 */
public record Reserve(Cell origin, Set<FighterRef> members) {
    /** Нельзя назначить больше участников одного полевого приказа. */
    public Reserve {
        Objects.requireNonNull(origin, "origin");
        members = Set.copyOf(members);
        if (members.isEmpty() || members.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Неверный состав резерва");
        }
    }
}
