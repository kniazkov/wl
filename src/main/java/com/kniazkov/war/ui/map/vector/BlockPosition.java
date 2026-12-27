package com.kniazkov.war.ui.map.vector;

/**
 * Координаты блока без привязки к масштабу и сцене.
 * @param column столбец блока
 * @param row строка блока
 */
public record BlockPosition(int column, int row) {
    /** Координаты карты ограничены шестнадцатью блоками по стороне. */
    public BlockPosition {
        int count = 256 / BlockRasterizer.BLOCK_CELLS;
        if (column < 0 || row < 0 || column >= count || row >= count) {
            throw new IllegalArgumentException("Блок вне максимальной карты");
        }
    }
}
