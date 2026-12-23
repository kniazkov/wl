package com.kniazkov.war.core.recruitment;

import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Цена рыцаря и вся свита, включая ещё скрытых от нанимателя спутников.
 * Номера воинов появятся только после оплаты.
 *
 * @param price плата за всю группу
 * @param companions спутники без самого рыцаря, хранятся в порядке строя
 */
public record KnightOffer(int price, List<UnitType> companions) {
    /** Наименьшая цена и шаг между соседними ценами. */
    public static final int PRICE_STEP = 250;
    /** Наибольшая цена всей группы. */
    public static final int MAX_PRICE = 1250;
    /** Максимум спутников одного рыцаря. */
    public static final int MAX_COMPANIONS = 5;

    /**
     * Проверяет цену и допустимость состава. Повторения типов в списке сохраняются.
     * @throws IllegalArgumentException если цена или свита нарушают правила найма
     */
    public KnightOffer {
        if (price < PRICE_STEP || price > MAX_PRICE || price % PRICE_STEP != 0) {
            throw new IllegalArgumentException("Недопустимая цена найма " + price);
        }
        if (companions.size() > MAX_COMPANIONS) {
            throw new IllegalArgumentException("Слишком много спутников");
        }
        companions = companions.stream().sorted(Comparator.comparingInt(UnitType::battleOrder)).toList();
        for (UnitType type : companions) {
            if (Collections.frequency(companions, type) > limit(type)) {
                throw new IllegalArgumentException("Недопустимый состав свиты для типа " + type.code());
            }
        }
    }

    /**
     * Определяет ограничение для одного типа воинов.
     * @param type проверяемый тип
     * @return сколько таких спутников может прийти, ноль для недоступного типа
     */
    public static int limit(UnitType type) {
        UnitCatalog units = UnitCatalog.V1;
        if (type == units.wizard() || type == units.dragon()) {
            return 2;
        }
        return type == units.devil() || type == units.demon() ? MAX_COMPANIONS : 0;
    }

    /**
     * Определяет очередь занятия мест в гарнизоне и за стенами.
     * @param units каталог этой партии
     * @return сначала рыцарь, затем спутники в порядке строя
     */
    public List<UnitType> placementOrder(UnitCatalog units) {
        var group = new ArrayList<>(companions);
        group.addFirst(units.knight());
        return List.copyOf(group);
    }
}
