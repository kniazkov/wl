package com.kniazkov.war.ui.map.vector;

/**
 * Границы единственного вычисления, включая обрезаемый запас.
 * @param interior публикуемая область в физических пикселях
 * @param padded временная область в физических пикселях
 * @param area та же временная область в мировых клеточных единицах
 */
public record RasterPlan(DeviceBounds interior, DeviceBounds padded, WorldBounds area) {
    /**
     * Оценивает полезную нагрузку обоих ARGB_PRE буферов в момент копирования.
     * @return число байтов пикселей, без заголовков Java и временной геометрии художника
     */
    public long pixelBytes() {
        return Math.addExact(interior.bytes(), padded.bytes());
    }
}
