package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.generation.placement.PlacementResult;
import java.util.List;

/** Дорожная сеть одной попытки до назначения производства, гарнизонов и цветов. */
public sealed interface RoadResult {
    /**
     * Дороги на прежнем рельефе. Координаты замков обозначают верхние левые клетки.
     * @param placement исходная расстановка без дорог
     * @param map независимый снимок с дорогами и мостами
     * @param groups группы местных дорог в порядке подключения замков
     * @param isolated замки без дороги или моста в первом кольце
     * @param trunks число независимых соединений между группами, включая случайные касания
     * @param bridges построенные переправы, каждая с одним или двумя пролётными участками
     */
    record Ready(PlacementResult.Ready placement, WorldMap map, List<List<Cell>> groups,
            List<Cell> isolated, int trunks, List<Bridge> bridges) implements RoadResult {
        /** Закрепляет списки за снимком. */
        public Ready {
            groups = groups.stream().map(List::copyOf).toList();
            isolated = List.copyOf(isolated);
            bridges = List.copyOf(bridges);
        }

        /** {@return ориентир по числу замков без дорог с округлением половины вверх} */
        public int plannedIsolated() {
            return (map.objects(Type.CASTLE).size() + 2) / 4;
        }

        /** {@return ориентир по числу трактов между фактически образованными группами} */
        public int plannedTrunks() {
            return groups.size() / 2;
        }
    }

    /**
     * Переход по прямой через русло. Обе береговые клетки входят в дорогу.
     * @param first первый берег
     * @param span клетки моста в порядке от первого берега
     * @param last противоположный берег
     */
    record Bridge(Cell first, List<Cell> span, Cell last) {
        /** Сохраняет клетки пролёта в порядке прохода. */
        public Bridge {
            span = List.copyOf(span);
        }
    }

    /**
     * Причина отказа до строительства дорог, включая отбраковку рельефа.
     * @param reason результат той же попытки на этапе расстановки
     */
    record Rejected(PlacementResult reason) implements RoadResult {
        /** Готовую расстановку всегда можно передать строителю дорог. */
        public Rejected {
            if (!(reason instanceof PlacementResult.Failure || reason instanceof PlacementResult.Rejected)) {
                throw new IllegalArgumentException("Ожидалась причина отказа");
            }
        }
    }
}
