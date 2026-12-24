package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.newgame.MapOptions;

/**
 * Число объектов к размещению после проверки рельефа.
 * @param castles все замки вместе со стартовыми
 * @param ruins руины
 * @param temples желаемое число храмов
 * @param libraries желаемое число библиотек
 */
public record ObjectCounts(int castles, int ruins, int temples, int libraries) {
    /**
     * Учитывает фактическую площадь суши с болотами. Половину округляет вверх.
     * @param map настройки карты
     * @param land число клеток суши без рек и прочей открытой воды
     * @return количество объектов каждого вида
     */
    public static ObjectCounts calculate(MapOptions map, int land) {
        if (land < 0 || land > map.size().area()) {
            throw new IllegalArgumentException("Неверная площадь суши");
        }
        int castles = (land * map.castles().factor() + 256) / 512;
        int ruins = (land * map.ruins().factor() + 512) / 1024;
        return switch (map.size()) {
            case SMALL -> new ObjectCounts(16, 8, 1, 1);
            case MEDIUM -> new ObjectCounts(castles, ruins, 2, 2);
            case LARGE -> new ObjectCounts(castles, ruins, 4, 3);
        };
    }
}
