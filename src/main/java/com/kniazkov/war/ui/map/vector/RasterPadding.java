package com.kniazkov.war.ui.map.vector;

/**
 * Ограниченный запас рабочего изображения: окружение для полей местности и фильтров.
 * Полная область каждой фигуры уже включает её выступы, тени и штрихи.
 * @param cells дополнительное окружение в клетках мира
 * @param pixels дополнительный запас сглаживания/фильтра в физических пикселях
 */
public record RasterPadding(int cells, int pixels) {
    /** Наибольший допустимый запас мира с каждой стороны блока. */
    public static final int MAX_CELLS = 8;
    /** Наибольший дополнительный физический запас с каждой стороны. */
    public static final int MAX_PIXELS = 64;

    /** Запас для первоначального вывода, художник сложного слоя может запросить больший. */
    public static final RasterPadding DEFAULT = new RasterPadding(2, 4);

    /** Не позволяет рабочему блоку превратиться в растр всего мира. */
    public RasterPadding {
        if (cells < 0 || cells > MAX_CELLS || pixels < 2 || pixels > MAX_PIXELS) {
            throw new IllegalArgumentException("Недопустимый запас растеризации");
        }
    }

    DeviceBounds expand(DeviceBounds interior, RasterScale scale) {
        int x = (int) Math.ceil(cells * scale.cellWidth()) + pixels;
        int y = (int) Math.ceil(cells * scale.cellHeight()) + pixels;
        return interior.padded(x, y);
    }
}
