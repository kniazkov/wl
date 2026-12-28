package com.kniazkov.war.ui.map.vector;

import java.awt.geom.AffineTransform;
import java.awt.image.DataBufferInt;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;

/**
 * Единственный лениво выделяемый пиксельный массив одного рабочего блока.
 * Размер ограничен физической рабочей областью, а не конкретной реализацией Java2D.
 */
public final class RasterScratch {
    private static final int[] MASKS = {0x00FF0000, 0x0000FF00, 0x000000FF, 0xFF000000};
    private final int capacity;
    private DataBufferInt data;
    private WritableRaster view;

    /**
     * Создаёт ещё не выделенный рабочий массив для одной последовательной фазы краски.
     * @param transform мировое преобразование блока
     * @param area область рабочего изображения в мировых клетках
     */
    public RasterScratch(AffineTransform transform, WorldBounds area) {
        // Растеризатор получает мировую область обратным преобразованием целых границ.
        long width = Math.round((area.right() - area.left()) * transform.getScaleX());
        long height = Math.round((area.bottom() - area.top()) * transform.getScaleY());
        capacity = Math.toIntExact(Math.multiplyExact(width, height));
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Недопустимый рабочий растр");
        }
    }

    /**
     * Резерв единственного массива одного физического рабочего блока.
     * @param padded рабочая область в физических пикселях
     * @return байты массива ARGB
     */
    public static long bytes(DeviceBounds padded) {
        return padded.bytes();
    }

    /**
     * Получает представление заданного размера; все запросы используют один массив.
     * @param width ширина запрошенного фрагмента
     * @param height высота запрошенного фрагмента
     * @return растровое представление того же физического резерва
     */
    public WritableRaster raster(int width, int height) {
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
