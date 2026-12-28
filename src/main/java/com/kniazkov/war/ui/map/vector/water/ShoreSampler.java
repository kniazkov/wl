package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Один переиспользуемый набор 9×9 исходных клеток и точные исходные отсчёты. */
final class ShoreSampler {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final int SIDE = ShoreLookup.SIDE;
    private static final int COUNT = SIDE * SIDE;
    private static final int WATER = Terrain.WATER.ordinal();
    private static final int HILL = Terrain.HILLS.ordinal();
    private static final int STONE = Terrain.MOUNTAINS.ordinal();
    private static final int WOOD = Terrain.FOREST.ordinal();
    private static final int CAP = 20000;
    static final long MEMORY = (long) COUNT * (Byte.BYTES + Integer.BYTES);
    private final ShoreSource source;
    private final byte[] terrain = new byte[COUNT];
    private final int[] opposite = new int[COUNT];
    private int column = Integer.MIN_VALUE;
    private int row = Integer.MIN_VALUE;
    private int oppositeCount;
    private boolean wet;

    ShoreSampler(ShoreSource source) {
        this.source = source;
    }

    float distance(int x, int y) {
        prepare(x, y);
        var a = ShoreLookup.axis(x);
        var b = ShoreLookup.axis(y);
        int squared = CAP;
        for (int k = 0; k < oppositeCount; k++) {
            int i = opposite[k];
            squared = Math.min(squared, a.box(i % SIDE) + b.box(i / SIDE));
        }
        // Приведение только после sqrt сохраняет Float32 и знак отрицательного нуля.
        return (float) ((wet ? 1 : -1) * Math.sqrt(squared));
    }

    void weights(int x, int y, ShoreBuffer target, int index) {
        prepare(x, y);
        var a = ShoreLookup.axis(x);
        var b = ShoreLookup.axis(y);
        double total = .00001;
        double hill = 0;
        double stone = 0;
        double wood = 0;
        // Точно исходный порядок обхода соседей по строкам: не перегруппировываем сумму.
        for (int i = 0; i < COUNT; i++) {
            int dx = a.center(i % SIDE);
            int dy = b.center(i / SIDE);
            int type = terrain[i];
            if (type != WATER && dx < ShoreLookup.LIMIT && dy < ShoreLookup.LIMIT) {
                double value = ShoreLookup.weight(dx + dy);
                total += value;
                if (type == HILL) {
                    hill += value;
                } else if (type == STONE) {
                    stone += value;
                } else if (type == WOOD) {
                    wood += value;
                }
            }
        }
        target.weights(index, (float) (hill / total), (float) (stone / total), (float) (wood / total));
    }

    private void prepare(int x, int y) {
        int col = Math.floorDiv(x, CELL);
        int line = Math.floorDiv(y, CELL);
        if (col == column && line == row) {
            return;
        }
        column = col;
        row = line;
        wet = source.terrain(col, line) == Terrain.WATER;
        oppositeCount = 0;
        for (int i = 0; i < COUNT; i++) {
            var code = source.terrain(col + i % SIDE - ShoreLookup.RADIUS, line + i / SIDE - ShoreLookup.RADIUS);
            terrain[i] = (byte) code.ordinal();
            if ((code == Terrain.WATER) != wet) {
                opposite[oppositeCount++] = i;
            }
        }
    }
}
