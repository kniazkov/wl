package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Ленивый байтовый кеш строгой водной маски; не дублирует численные поля. */
final class RiverWaveField {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final byte DRY = 1;
    private static final byte SEA = 2;
    private static final byte RIVER = 3;
    private final RiverField field;
    private final LandscapeGeometry geography;
    private final byte[] mask;

    RiverWaveField(RiverField field, LandscapeGeometry geography) {
        this.field = field;
        this.geography = geography;
        mask = new byte[Math.multiplyExact(field.plan().width(), field.plan().height())];
    }

    RiverWavePoint sample(double x, double y) {
        int u = Math.toIntExact(Math.round(x));
        int v = Math.toIntExact(Math.round(y));
        var point = field.sample(u, v);
        var axis = point.channel();
        return new RiverWavePoint(point.distance(), point.inland(), axis.tangentX(), axis.tangentY(), river(u, v));
    }

    private boolean river(int x, int y) {
        // Та же нормализация истинного края мира, что у ShoreSource.
        int size = geography.size() - 1;
        var cell = new Cell(Math.clamp(Math.floorDiv(x, CELL), 0, size),
                Math.clamp(Math.floorDiv(y, CELL), 0, size));
        return geography.terrain(cell) == Terrain.RIVER;
    }

    boolean wet(RiverWaveBounds bounds, boolean inland) {
        // Квадратичная кривая целиком лежит в выпуклом охвате её точек.
        // Проверяем даже прямоугольник с обязательным запасом AA.
        for (int y = bounds.top(); y <= bounds.bottom(); y++) {
            RiverCancellation.check();
            for (int x = bounds.left(); x <= bounds.right(); x++) {
                byte side = side(x, y);
                if (side == DRY || !inland && side == RIVER) {
                    return false;
                }
            }
        }
        return true;
    }

    private byte side(int x, int y) {
        var plan = field.plan();
        if (x < plan.left() || x >= plan.right() || y < plan.top() || y >= plan.bottom()) {
            throw new IndexOutOfBoundsException("Гребень вне запаса водной маски");
        }
        int index = (y - plan.top()) * plan.width() + x - plan.left();
        if (mask[index] == 0) {
            mask[index] = !field.sample(x, y).wet() ? DRY : river(x, y) ? RIVER : SEA;
        }
        return mask[index];
    }
}
