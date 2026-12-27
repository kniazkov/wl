package com.kniazkov.war.ui.map.vector;

import java.util.Objects;

/**
 * Ключ готового блока. Сцена имеет идентичность экземпляра, а не размер или хеш географии.
 * @param scene неизменяемая сцена открытой карты
 * @param variant идентификатор оформления со всеми параметрами художника
 * @param scale фактический физический масштаб
 * @param column столбец блока
 * @param row строка блока
 */
public record RasterKey(VectorScene scene, String variant, RasterScale scale, int column, int row) {
    /** Проверяет координаты и обязательные составляющие ключа. */
    public RasterKey {
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(variant, "variant");
        Objects.requireNonNull(scale, "scale");
        int count = (scene.geometry().size() + BlockRasterizer.BLOCK_CELLS - 1) / BlockRasterizer.BLOCK_CELLS;
        if (variant.isBlank() || column < 0 || row < 0 || column >= count || row >= count) {
            throw new IllegalArgumentException("Недопустимый ключ блока");
        }
    }

    /** {@return точная внутренняя область ожидаемого изображения} */
    public DeviceBounds bounds() {
        return BlockRasterizer.interior(scene.geometry().size(), column, row, scale);
    }
}
