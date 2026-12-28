package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Пять исходных полей одной полосы; материалы вычисляются только по требованию. */
final class ShoreDetailField {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private final ShorePlan owners;
    private final ShoreMaterials materials;
    private final ShoreSource source;

    ShoreDetailField(ShorePlan core, Shoreline line) {
        owners = ShoreDetailPlan.owners(core);
        materials = line.materials(ShoreDetailPlan.field(core));
        source = line.source();
    }

    ShorePlan owners() {
        return owners;
    }

    ShorePlan owners(int reach) {
        if (reach < 0 || reach > ShoreDetailPlan.OWNER_HALO) {
            throw new IllegalArgumentException("Недопустимый запас владельцев береговых деталей");
        }
        int inset = ShoreDetailPlan.OWNER_HALO - reach;
        return new ShorePlan(owners.left() + inset, owners.top() + inset,
                owners.right() - inset, owners.bottom() - inset);
    }

    ShoreField shore() {
        return materials.shore();
    }

    float bank(int x, int y) {
        return materials.value(ShoreMaterial.BANK, x, y);
    }

    boolean validOwner(int x, int y) {
        return x >= 0 && x < source.columns() * CELL && y >= 0 && y < source.rows() * CELL;
    }

    boolean river(double x, double y) {
        return source.terrain((int) Math.floor(x / CELL), (int) Math.floor(y / CELL)) == Terrain.RIVER;
    }

    // Полная ограничивающая область фигуры (включая её AA) не пересекает русло.
    boolean riverFree(ShorePlan footprint) {
        for (int y = Math.floorDiv(footprint.top(), CELL); y <= Math.floorDiv(footprint.bottom() - 1, CELL); y++) {
            for (int x = Math.floorDiv(footprint.left(), CELL);
                    x <= Math.floorDiv(footprint.right() - 1, CELL); x++) {
                if (source.terrain(x, y) == Terrain.RIVER) {
                    return false;
                }
            }
        }
        return true;
    }
}
