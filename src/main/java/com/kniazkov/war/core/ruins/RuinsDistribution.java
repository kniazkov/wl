package com.kniazkov.war.core.ruins;

import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;

/** Открытые правила распределения наград. Не содержат результатов генерации конкретной карты. */
public final class RuinsDistribution {
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    /** Два особых бонуса всегда охраняют драконы. */
    public static final int SPECIAL = 2;

    /** Равновероятные варианты подкрепления в порядке розыгрыша. */
    public static final List<UnitType> ALLIES = List.of(
            TYPES.wizard(), TYPES.devil(), TYPES.demon(), TYPES.dragon());

    /** Десять равновероятных исходов выбора стража золота и обычного бонуса. */
    public static final List<UnitType> GUARDS = List.of(
            TYPES.wizard(), TYPES.wizard(), TYPES.wizard(), TYPES.wizard(),
            TYPES.devil(), TYPES.devil(), TYPES.devil(), TYPES.demon(), TYPES.demon(), TYPES.dragon());

    private RuinsDistribution() {
    }

    /**
     * Находит размер каждой из двух равных долей. Остаток приходится на подкрепления.
     * @param sites исходное число руин
     * @return число денежных наград, равное числу обычных бонусов
     */
    public static int share(int sites) {
        return Math.max(0, sites - SPECIAL) / 3;
    }
}
