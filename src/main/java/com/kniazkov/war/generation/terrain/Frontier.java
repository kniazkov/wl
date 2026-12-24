package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;
import java.util.Arrays;

/**
 * Граница растущих участков. Клетка попадает в выборку по одному разу за каждую общую
 * сторону с участком. Внутренние углы поэтому заполняются быстрее выступающих мысов.
 */
final class Frontier {
    private final Field field;
    private final Terrain target;
    private int[] cells = new int[64];
    private int count;

    Frontier(Field field, Terrain target) {
        this.field = field;
        this.target = target;
    }

    void extend(int position) {
        for (int step : field.steps) {
            int next = position + step;
            if (field.tiles[next] == target) {
                if (count == cells.length) {
                    cells = Arrays.copyOf(cells, count * 2);
                }
                cells[count++] = next;
            }
        }
    }

    int take() {
        while (count > 0) {
            int index = field.random.nextInt(count);
            int next = cells[index];
            cells[index] = cells[--count];
            if (field.tiles[next] == target) {
                return next;
            }
        }
        return -1;
    }
}
