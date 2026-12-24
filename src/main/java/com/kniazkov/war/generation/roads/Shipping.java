package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Возможности перевозки на карте с готовыми дорогами до назначения войск.
 * @param ports замки, у которых строительство корабля даёт полезную переправу
 * @param alternatives для каждого старта с обязательным перелётом его доступные по суше нейтральные цели
 */
public record Shipping(Set<Cell> ports, Map<Cell, List<Cell>> alternatives) {
    /** Сохраняет независимые от расчёта наборы верхних левых клеток. */
    public Shipping {
        ports = Set.copyOf(ports);
        alternatives = alternatives.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> List.copyOf(entry.getValue())));
    }

    /**
     * Сравнивает подходы по суше и с одним рейсом. Проходимость оценивается без результатов боёв.
     * @param roads карта и предварительные старты одной попытки
     * @return верфи и потребность в летающих войсках
     */
    public static Shipping evaluate(RoadResult.Ready roads) {
        var shores = new Shores(new RoadGrid(roads.map()), roads.placement().terrain().land());
        var alternatives = new HashMap<Cell, List<Cell>>();
        var starts = roads.placement().starts();
        for (Cell start : starts) {
            if (shores.requiresFlight(start)) {
                alternatives.put(start, shores.neighbors(start, starts));
            }
        }
        return new Shipping(shores.ports(), alternatives);
    }
}
