package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.geom.AffineTransform;
import java.awt.image.DataBufferInt;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;

/**
 * Единственный лениво выделяемый пиксельный массив одного рабочего блока.
 * Размер ограничен физической рабочей областью, а не конкретной реализацией Java2D.
 */
final class MeadowScratch {
    private static final int[] MASKS = {0x00FF0000, 0x0000FF00, 0x000000FF, 0xFF000000};
    private final int capacity;
    private DataBufferInt data;
    private WritableRaster view;

    MeadowScratch(AffineTransform transform, WorldBounds area) {
        // Растеризатор получает мировую область обратным преобразованием целых границ.
        long width = Math.round((area.right() - area.left()) * transform.getScaleX());
        long height = Math.round((area.bottom() - area.top()) * transform.getScaleY());
        capacity = Math.toIntExact(Math.multiplyExact(width, height));
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Недопустимый рабочий растр");
        }
    }

    WritableRaster raster(int width, int height) {
        if (width <= 0 || height <= 0 || (long) width * height > capacity) {
            throw new IllegalArgumentException("Запрос краски превышает резерв рабочего блока");
        }
        if (data == null) {
            data = new DataBufferInt(capacity);
        }
        if (view == null || view.getWidth() != width || view.getHeight() != height) {
            // Представление запроса не выделяет второй массив, даже при изменении размера.
            view = Raster.createPackedRaster(data, width, height, width, MASKS, null);
        }
        return view;
    }
}
