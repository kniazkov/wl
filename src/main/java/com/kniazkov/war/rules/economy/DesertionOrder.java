package com.kniazkov.war.rules.economy;

import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.List;

/** Очерёдность типов при нехватке жалования, независимо от порядка боя. */
public final class DesertionOrder {
    private DesertionOrder() {
    }

    /**
     * Ставит рыцарей после кораблей, сохраняя общий порядок остальных типов.
     * @param catalog типы действующей версии партии
     * @return неизменяемая очередь дезертирства
     */
    public static List<UnitType> priority(UnitCatalog catalog) {
        var result = new ArrayList<>(catalog.all());
        result.remove(catalog.knight());
        result.addLast(catalog.knight());
        return List.copyOf(result);
    }
}
