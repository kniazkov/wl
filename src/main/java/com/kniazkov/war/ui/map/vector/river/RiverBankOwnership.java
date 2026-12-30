package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;

/** Дополнение полного AA-охвата к существующему морскому riverFree. */
final class RiverBankOwnership {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private final LandscapeGeometry geography;

    RiverBankOwnership(LandscapeGeometry geography) {
        this.geography = geography;
    }

    boolean owner(int x, int y) {
        return owner(x, y, 16);
    }

    boolean owner(int x, int y, int reach) {
        int side = geography.size() * CELL;
        return x >= 0 && y >= 0 && x < side && y < side
                && intersects(new ShorePlan(x - reach, y - reach, x + reach + 1, y + reach + 1));
    }

    boolean intersects(ShorePlan plan) {
        int last = geography.size() - 1;
        for (int y = Math.floorDiv(plan.top(), CELL); y <= Math.floorDiv(plan.bottom() - 1, CELL); y++) {
            RiverCancellation.check();
            for (int x = Math.floorDiv(plan.left(), CELL); x <= Math.floorDiv(plan.right() - 1, CELL); x++) {
                if (geography.terrain(new Cell(Math.clamp(x, 0, last), Math.clamp(y, 0, last))) == Terrain.RIVER) {
                    return true;
                }
            }
        }
        return false;
    }
}
