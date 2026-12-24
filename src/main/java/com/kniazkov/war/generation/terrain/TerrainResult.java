package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.generation.validation.Landmasses;
import java.util.List;

/** Итог построения рельефа одной попытки. Только на принятой суше можно начинать расстановку. */
public sealed interface TerrainResult {
    /**
     * Исходная география без объектов и дорог.
     * @param map неизменяемая местность
     * @param land нумерация участков суши после прокладки рек
     * @param objects сколько объектов предстоит расставить
     * @param passes лесные перевалы для проверки после прокладки дорог
     */
    record Ready(WorldMap map, Landmasses land, ObjectCounts objects, List<ForestPass> passes)
            implements TerrainResult {
        /** Закрепляет контрольные клетки за этим вариантом. */
        public Ready {
            passes = List.copyOf(passes);
        }
    }

    /** Причины, по которым попытка завершилась до расстановки. */
    enum Failure implements TerrainResult {
        /** Не удалось выдержать площадь при сохранении проливов. */
        COASTLINE,
        /** Число или площади массивов после прокладки рек не подходят для выбранной географии. */
        LANDMASSES,
        /** На архипелаге не хватает островов с местом под приморский замок. */
        ISLAND_SITES,
        /** Не хватило места для массивов и примыкающих к ним холмов. */
        HIGHLANDS
    }
}
