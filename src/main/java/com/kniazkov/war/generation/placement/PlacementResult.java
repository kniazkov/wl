package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.generation.terrain.TerrainResult;
import java.util.List;

/** Результат одной попытки расставить неподвижные объекты до прокладки дорог. */
public sealed interface PlacementResult {
    /**
     * Замки и особые места на исходном рельефе. Участки суши нумеруются от единицы.
     * @param terrain исходный рельеф, площади, нормы и перевалы этой же попытки
     * @param map новый снимок с объектами без сведений о гарнизонах и наградах
     * @param starts намеченные стартовые замки без назначения цветов
     * @param castlesByIsland число замков для каждой площади из списка массивов, включая нули
     * @param shortages нехватка мест для храмов и библиотек
     */
    record Ready(TerrainResult.Ready terrain, WorldMap map, List<Cell> starts, List<Integer> castlesByIsland,
            List<Shortage> shortages) implements PlacementResult {
        /** Фиксирует расстановку и результаты жеребьёвок независимо от временных списков. */
        public Ready {
            starts = List.copyOf(starts);
            castlesByIsland = List.copyOf(castlesByIsland);
            shortages = List.copyOf(shortages);
        }
    }

    /**
     * Нехватка мест для зданий, число которых разрешено уменьшить.
     * @param type храм или библиотека
     * @param missing сколько зданий не удалось разместить
     * @param reason причина пропуска
     */
    record Shortage(MapObject.Type type, int missing, Reason reason) {
    }

    /** Причина уменьшения числа зданий. */
    enum Reason {
        /** Недостаточно клеток, доступных от замка подходящим способом. */
        NO_ACCESS,
        /** Общие клетки потребовались другому виду зданий. */
        SHARED_SITES
    }

    /**
     * Рельеф отклонён до начала расстановки. Номер попытки всё равно израсходован.
     * @param reason исходная причина отказа
     */
    record Rejected(TerrainResult.Failure reason) implements PlacementResult {
    }

    /** Причины отказа после получения рельефа. Частичная карта наружу не передаётся. */
    enum Failure implements PlacementResult {
        /** Не хватает связанных площадок для обязательных замков на суше и у воды. */
        CASTLES,
        /** Нет нужного числа мест для руин с сохранением проходов. */
        RUINS
    }
}
