package com.kniazkov.war.ui.map.vector;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Objects;

/**
 * Готовый независимый буфер блока, без ссылки на рабочий запас.
 * После передачи в представление содержимое изображения не изменяется.
 * @param scale физический масштаб подготовки
 * @param bounds границы в общей растровой сетке мира
 * @param image подготовленное изображение внутренней области
 */
public record RasterBlock(RasterScale scale, DeviceBounds bounds, BufferedImage image) {
    /** Проверяет соответствие буфера области и формат с альфа-каналом. */
    public RasterBlock {
        Objects.requireNonNull(scale, "scale");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(image, "image");
        if (image.getWidth() != bounds.width() || image.getHeight() != bounds.height()
                || image.getType() != BufferedImage.TYPE_INT_ARGB_PRE) {
            throw new IllegalArgumentException("Несогласованный буфер блока");
        }
    }

    /**
     * Отображает физические пиксели один к одному через уже масштабированное перо.
     * Сдвиг всей мировой сетки округляется один раз, одинаково для соседних блоков.
     * @param pen перо в логических пикселях карты, после общего преобразования камеры
     */
    public void draw(Graphics2D pen) {
        if (!scale.equals(RasterScale.from(pen))) {
            throw new IllegalArgumentException("Масштаб блока не соответствует перу");
        }
        var current = pen.getTransform();
        double tx = current.getTranslateX();
        double ty = current.getTranslateY();
        // После композиции с текущим преобразованием это единичный масштаб
        // и целочисленная физическая координата, а не повторное увеличение изображения.
        var placement = AffineTransform.getTranslateInstance(
                (bounds.left() + Math.round(tx) - tx) / scale.x(),
                (bounds.top() + Math.round(ty) - ty) / scale.y());
        placement.scale(1 / scale.x(), 1 / scale.y());
        pen.drawImage(image, placement, null);
    }
}
