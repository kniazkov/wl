package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import java.util.Objects;

/**
 * Общая сторона двух настоящих клеток: открытая вода справа; слева суша либо русло.
 * @param water клетка WATER
 * @param side ориентация общей стороны
 * @param neighbor исходная местность за общей стороной, не WATER
 */
public record WaterInterface(Cell water, WaterSide side, Terrain neighbor) {
    /** Проверяет тип второго участника интерфейса. */
    public WaterInterface {
        Objects.requireNonNull(water);
        Objects.requireNonNull(side);
        Objects.requireNonNull(neighbor);
        if (neighbor == Terrain.WATER) {
            throw new IllegalArgumentException("Граница двух клеток открытой воды не является берегом");
        }
    }

    /** {@return другая клетка, суша либо русло} */
    public Cell other() {
        return water.step(side.outward());
    }

    /** {@return первая вершина общего ребра} */
    public Cell from() {
        return side.from(water);
    }

    /** {@return последняя вершина общего ребра} */
    public Cell to() {
        return side.to(water);
    }

    /** {@return это устье, а не сухой берег} */
    public boolean mouth() {
        return neighbor == Terrain.RIVER;
    }
}
