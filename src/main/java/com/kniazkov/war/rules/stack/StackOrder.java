package com.kniazkov.war.rules.stack;

import com.kniazkov.war.core.unit.Unit;
import java.util.Comparator;

/**
 * Обычный порядок строя до боевых поправок. Стабильная сортировка сохраняет порядок
 * равноценных рыцарей. Перед объединением прибывших ставим после находившихся на месте.
 */
public enum StackOrder implements Comparator<Unit> {
    /** Общий объект сравнения без данных партии. */
    INSTANCE;

    @Override
    public int compare(Unit first, Unit second) {
        int type = Integer.compare(first.type().battleOrder(), second.type().battleOrder());
        if (type != 0) {
            return type;
        }
        if (first.type().canCarryBonuses()) {
            return Integer.compare(first.bonusValue(), second.bonusValue());
        }
        int strength = Integer.compare(first.strength(), second.strength());
        return strength == 0 ? first.id().compareTo(second.id()) : strength;
    }
}
