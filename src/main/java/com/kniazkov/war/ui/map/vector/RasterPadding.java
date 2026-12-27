package com.kniazkov.war.ui.map.vector;

/**
 * Ограниченный запас рабочего изображения: окружение для полей местности и фильтров.
 * Полная область каждой фигуры уже включает её выступы, тени и штрихи.
 * @param cells дополнительное окружение в клетках мира
 * @param pixels дополнительный запас сглаживания/фильтра в физических пикселях
 */
public record RasterPadding(int cells, int pixels) {
    /** Запас для первоначального вывода, художник сложного слоя может запросить больший. */
    public static final RasterPadding DEFAULT = new RasterPadding(2, 4);

    /** Не позволяет рабочему блоку превратиться в растр всего мира. */
    public RasterPadding {
        if (cells < 0 || cells > 8 || pixels < 2 || pixels > 64) {
            throw new IllegalArgumentException("Недопустимый запас растеризации");
        }
    }

    DeviceBounds expand(DeviceBounds interior, RasterScale scale) {
        int x = (int) Math.ceil(cells * scale.cellWidth()) + pixels;
        int y = (int) Math.ceil(cells * scale.cellHeight()) + pixels;
        return interior.padded(x, y);
    }
}
