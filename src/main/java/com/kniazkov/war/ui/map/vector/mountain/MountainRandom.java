package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import java.util.concurrent.CancellationException;
import java.util.function.DoubleSupplier;

/** Независимая последовательность параметров одной вершины или одного ребра, не игровой RNG. */
final class MountainRandom implements DoubleSupplier {
    private int state;

    MountainRandom(Cell cell, int kind) {
        int value = (cell.x() + 287) * 374761393 ^ (cell.y() + 7) * 668265263 ^ (10271 + kind) * 1274126177;
        value = (value ^ value >>> 13) * 1274126177;
        state = value ^ value >>> 16;
    }

    @Override
    public double getAsDouble() {
        // Точно целочисленная арифметика LCG макета, но свой seed каждого владельца.
        state = state * 1664525 + 1013904223;
        return Integer.toUnsignedLong(state) / 4294967296.0;
    }

    static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Подготовка гор отменена");
        }
    }
}
