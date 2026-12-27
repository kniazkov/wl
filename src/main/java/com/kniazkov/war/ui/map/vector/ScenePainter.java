package com.kniazkov.war.ui.map.vector;

import java.awt.Graphics2D;
import java.util.List;

/** Художник ограниченной области в мировых клеточных единицах, не растеризатор и не кэш. */
@FunctionalInterface
public interface ScenePainter {
    /**
     * Рисует исходную поверхность и полные фигуры в переданном глобальном порядке.
     * Не следует обрезать фигуру по клетке-владельцу или изменять её геометрию на стыке.
     * @param pen перо с установленным мировым преобразованием и рабочей областью буфера
     * @param geometry неизменяемая география, вне мира данных о клетках нет
     * @param area рабочая область с запасом, может выступать за край мира
     * @param figures пересекающие рабочую область полные фигуры в глобальном порядке
     */
    void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures);

    /**
     * Верхняя граница дополнительных пиксельных буферов художника до начала вычисления.
     * @param padded физическая рабочая область
     * @return число дополнительных байтов, без временной геометрии
     */
    default long scratchBytes(DeviceBounds padded) {
        return 0;
    }
}
