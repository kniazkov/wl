package com.kniazkov.war.ui.map.vector;

/**
 * Границы единственного вычисления, включая обрезаемый запас.
 * @param interior публикуемая область в физических пикселях
 * @param padded временная область в физических пикселях
 * @param area та же временная область в мировых клеточных единицах
 * @param scratchBytes дополнительная верхняя граница пиксельных буферов художника
 */
public record RasterPlan(DeviceBounds interior, DeviceBounds padded, WorldBounds area, long scratchBytes) {
    /** Проверяет неотрицательный рабочий резерв. */
    public RasterPlan {
        if (scratchBytes < 0) {
            throw new IllegalArgumentException("Отрицательный резерв художника");
        }
    }

    /**
     * План без дополнительных растров художника.
     * @param interior публикуемая область
     * @param padded временная область
     * @param area мировая область
     */
    public RasterPlan(DeviceBounds interior, DeviceBounds padded, WorldBounds area) {
        this(interior, padded, area, 0);
    }

    /**
     * Оценивает консервативно оба ARGB_PRE буфера и пиксельный резерв художника.
     * @return число байтов пикселей, без заголовков Java и временной геометрии художника
     */
    public long pixelBytes() {
        return Math.addExact(Math.addExact(interior.bytes(), padded.bytes()), scratchBytes);
    }
}
