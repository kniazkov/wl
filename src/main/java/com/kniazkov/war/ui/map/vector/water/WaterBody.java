package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import java.util.Objects;

/**
 * Кардинально связный массив настоящих клеток WATER, не компонент судоходного графа.
 * @param origin первая клетка массива в порядке строк
 * @param count число клеток открытой воды
 * @param touchesEdge касается края мира (берег за краем не рисуется)
 */
public record WaterBody(Cell origin, int count, boolean touchesEdge) {
    /** Проверяет непустой массив. */
    public WaterBody {
        Objects.requireNonNull(origin);
        if (count <= 0) {
            throw new IllegalArgumentException("Пустой водоём");
        }
    }
}
