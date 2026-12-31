package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Каноническая отрисовка: все тени прежде растений в возрастающем мировом y/x. */
final class SwampTuftRenderer {
    private static final long CELL_PHASE = 0x42f119ea91c2b9d3L;
    private static final long EDGE_PHASE = 0x13e7afecc7613a55L;
    private static final long SHAPE_PHASE = 0x83484c172a9d581fL;
    private final LandscapeGeometry geography;
    private final SwampLandscape landscape;
    private final SwampNoise noise;

    SwampTuftRenderer(LandscapeGeometry geography, SwampLandscape landscape, SwampNoise noise) {
        this.geography = geography;
        this.landscape = landscape;
        this.noise = noise;
    }

    void draw(Graphics2D pen, WorldBounds area) {
        var visible = ShorePlan.forArea(area);
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            for (int y = Math.floorDiv(visible.top(), SwampTuftTile.PIXELS);
                 y <= Math.floorDiv(visible.bottom() - 2, SwampTuftTile.PIXELS); y++) {
                SwampNeighborhood.checkpoint();
                for (int x = Math.floorDiv(visible.left(), SwampTuftTile.PIXELS);
                     x <= Math.floorDiv(visible.right() - 2, SwampTuftTile.PIXELS); x++) {
                    var tile = new SwampTuftTile(x, y);
                    if (SwampNeighborhood.near(geography, tile.candidates())) {
                        paint(local, tile);
                    }
                }
            }
        } finally {
            local.dispose();
        }
    }

    List<SwampTuft> stands(SwampTuftTile tile) {
        var plan = tile.field();
        var distance = landscape.distance(plan);
        var field = landscape.region(plan, distance);
        int limit = geography.size() * RasterScale.CELL_PIXELS;
        var generator = new SwampTuftCandidates(field, distance, noise, limit, limit, true);
        var candidates = new ArrayList<SwampTuft>();
        var selection = new SwampTuftSelection();
        Consumer<SwampTuft> receiver = tuft -> {
            if (tile.considers(tuft)) {
                candidates.add(tuft);
                selection.add(tuft);
            }
        };
        visitCells(tile.candidates(), generator, receiver);
        visitEdge(tile.candidates(), generator, receiver);
        return selection.select(candidates).stream().filter(tile::paints).toList();
    }

    private void visitCells(ShorePlan area, SwampTuftCandidates generator, Consumer<SwampTuft> receiver) {
        int left = Math.max(0, Math.floorDiv(area.left(), 36) - 1);
        int right = Math.min(geography.size() - 1, Math.floorDiv(area.right() - 1, 36) + 1);
        int top = Math.max(0, Math.floorDiv(area.top(), 36) - 1);
        int bottom = Math.min(geography.size() - 1, Math.floorDiv(area.bottom() - 1, 36) + 1);
        for (int y = top; y <= bottom; y++) {
            SwampNeighborhood.checkpoint();
            for (int x = left; x <= right; x++) {
                var owner = new Cell(x, y);
                if (geography.terrain(owner) == Terrain.SWAMP) {
                    generator.cell(owner, SwampTuftCandidates.random(geography.fingerprint(),
                            SwampTuftCandidates.key(0, x, y, 0), CELL_PHASE), receiver);
                }
            }
        }
    }

    private void visitEdge(ShorePlan area, SwampTuftCandidates generator, Consumer<SwampTuft> receiver) {
        int limit = geography.size() * RasterScale.CELL_PIXELS;
        for (int y = Math.max(3, area.top() | 1); y < Math.min(limit, area.bottom()); y += 2) {
            SwampNeighborhood.checkpoint();
            for (int x = Math.max(1, area.left() | 1); x < Math.min(limit, area.right()); x += 2) {
                generator.edge(x, y, SwampTuftCandidates.random(geography.fingerprint(),
                        SwampTuftCandidates.key(3, x, y, 0), EDGE_PHASE), receiver);
            }
        }
    }

    SwampTuftGeometry.Layers geometry(SwampTuft tuft) {
        return new SwampTuftGeometry(tuft,
                SwampTuftCandidates.random(geography.fingerprint(), tuft.priority(), SHAPE_PHASE)).build();
    }

    private void paint(Graphics2D pen, SwampTuftTile tile) {
        var stands = stands(tile);
        if (stands.isEmpty()) {
            return;
        }
        var transform = pen.getTransform();
        var bounds = tile.bounds(transform);
        // Java2D может изменить округление кривой при разрезании короткого
        // пути текущим clip. Растеризуем весь канонический квадрат независимо
        // от внешнего запроса; в общий растр переносим его пиксели один к одному.
        int padX = SwampTuftTile.padding(transform.getScaleX());
        int padY = SwampTuftTile.padding(transform.getScaleY());
        var image = new BufferedImage(bounds.width + 2 * padX, bounds.height + 2 * padY,
                BufferedImage.TYPE_INT_ARGB_PRE);
        var local = image.createGraphics();
        try {
            local.setRenderingHints(pen.getRenderingHints());
            local.translate(padX - bounds.x, padY - bounds.y);
            local.transform(transform);
            drawStands(local, stands);
        } finally {
            local.dispose();
        }
        var target = (Graphics2D) pen.create();
        try {
            target.setTransform(new AffineTransform());
            target.setComposite(AlphaComposite.SrcOver);
            target.drawImage(image, bounds.x, bounds.y, bounds.x + bounds.width, bounds.y + bounds.height,
                    padX, padY, padX + bounds.width, padY + bounds.height, null);
        } finally {
            target.dispose();
        }
    }

    private void drawStands(Graphics2D pen, List<SwampTuft> stands) {
        for (boolean shadows : new boolean[]{true, false}) {
            for (var tuft : stands) {
                SwampNeighborhood.checkpoint();
                var layers = geometry(tuft);
                for (var shape : shadows ? layers.shadows() : layers.plants()) {
                    shape.paint(pen);
                }
            }
        }
    }
}
