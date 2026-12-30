package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShoreDetailMask;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;

/** Мелкая растительность и блики. Полосы физических пикселей не перекрываются. */
final class SwampMicroRenderer {
    private final LandscapeGeometry geography;
    private final SwampLandscape landscape;

    SwampMicroRenderer(LandscapeGeometry geography, SwampLandscape landscape) {
        this.geography = geography;
        this.landscape = landscape;
    }

    void draw(Graphics2D pen, WorldBounds area, boolean... groups) {
        var visible = ShorePlan.forArea(area);
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            for (int y = Math.floorDiv(visible.top(), SwampMicroTile.PIXELS);
                 y <= Math.floorDiv(visible.bottom() - 2, SwampMicroTile.PIXELS); y++) {
                SwampNeighborhood.checkpoint();
                for (int x = Math.floorDiv(visible.left(), SwampMicroTile.PIXELS);
                     x <= Math.floorDiv(visible.right() - 2, SwampMicroTile.PIXELS); x++) {
                    var tile = new SwampMicroTile(x, y);
                    if (SwampNeighborhood.near(geography, tile.core())) {
                        paint(local, tile, groups);
                    }
                }
            }
        } finally {
            local.dispose();
        }
    }

    private void paint(Graphics2D pen, SwampMicroTile tile, boolean... groups) {
        var field = landscape.region(tile.field());
        var generator = new SwampMicroGenerator(field);
        var paths = new SwampMicroPaths(SwampMicroTile.owners());
        visit(tile, generator, paths);
        // Для всех регионов вычисляется весь тот же канонический квадрат,
        // в том числе за рамкой блока: составной путь и знак AA одинаковы.
        var transform = pen.getTransform();
        for (boolean pool : groups) {
            var local = (Graphics2D) pen.create();
            try {
                local.setTransform(new AffineTransform());
                local.clip(ShoreDetailMask.clip(tile.bounds(transform), transform, (x, y) ->
                        accepts(generator, pool, x, y) ? 1 : -1, true));
                local.setTransform(transform);
                for (var band : SwampMicroBand.values()) {
                    if (band.pool() == pool) {
                        paths.paint(local, band);
                    }
                }
            } finally {
                local.dispose();
            }
        }
    }

    private static boolean accepts(SwampMicroGenerator generator, boolean pool, double x, double y) {
        // Проверяется каждый физический пиксель, а не только начало и конец
        // исходного блика; AA не может выйти на сухую траву/настоящую воду.
        return pool ? generator.at(SwampMaterial.POOLS, x, y) >= .31
                : generator.at(SwampMaterial.WET, x, y) > 0;
    }

    private void visit(SwampMicroTile tile, SwampMicroGenerator generator, SwampMicroPaths paths) {
        int left = tile.column() * SwampMicroTile.CELLS;
        int top = tile.row() * SwampMicroTile.CELLS;
        for (int y = Math.max(0, top - 1); y <= Math.min(geography.size() - 1, top + SwampMicroTile.CELLS); y++) {
            SwampNeighborhood.checkpoint();
            for (int x = Math.max(0, left - 1);
                 x <= Math.min(geography.size() - 1, left + SwampMicroTile.CELLS); x++) {
                var owner = new Cell(x, y);
                if (geography.terrain(owner) == Terrain.SWAMP) {
                    generator.cell(owner, SwampMicroGenerator.ownerRandom(geography.fingerprint(), owner), paths::add);
                }
            }
        }
    }
}
