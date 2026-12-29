package com.kniazkov.war.ui.map.vector.river;

/**
 * Мировой перспективный отсчёт.
 * @param distance знаковое поле канала
 * @param travel каноническая метрика вдоль оси
 * @param transverse поперечное смещение
 * @param tangentX горизонтальная компонента оси
 * @param tangentY вертикальная компонента оси
 */
public record RiverChannelPoint(double distance, double travel, double transverse, double tangentX, double tangentY) {
    static final RiverChannelPoint EMPTY = new RiverChannelPoint(-RiverProjection.FAR, 0, 0, 1, 0);
}
