package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import java.util.List;
import java.util.OptionalInt;

/** Срок прибытия всей группы по оставшейся части маршрута к объекту. */
public final class TravelTime {
    private TravelTime() {
    }

    /**
     * Использует реальные остатки каждого участника. Перед дорогим шагом остаток хода сгорает.
     * @param map география партии
     * @param types каталог войск этой партии
     * @param units фактический состав
     * @param order действующий маршрут
     * @param encounter нужен ли последний шаг на штурм или обследование руин
     * @return сколько раз нужно восстановить движение, либо пустой результат при непроходимом пути
     */
    public static OptionalInt delay(WorldMap map, UnitCatalog types, List<Unit> units, MoveOrder order,
                                    boolean encounter) {
        var party = new TravelParty(types, units);
        var points = party.initial();
        int delay = 0;
        int limit = order.route().size() - (encounter ? 1 : 0);
        for (int i = order.cursor(); i < limit; i++) {
            var step = party.step(map, order.route().get(i), points);
            if (step.isEmpty()) {
                return OptionalInt.empty();
            }
            var movement = step.orElseThrow();
            if (movement.nextRound()) {
                delay++;
            }
            points = movement.remaining();
        }
        // Даже рыцарю, которого несёт грифон, нужны два собственных очка для атаки.
        if (encounter && points.stream().anyMatch(left -> left < 2)) {
            delay++;
        }
        return OptionalInt.of(delay);
    }
}
