package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.RoadSegment;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимые полные проверки геометрии и фиксированные миры для посадок. */
final class ForestPlacementFixture {
    private ForestPlacementFixture() {
    }

    static void verifyBases(WorldMap map, List<VectorFigure> figures) {
        var positions = new HashSet<String>();
        for (var figure : figures) {
            assertEquals(FigureLayer.FOREST, figure.layer());
            assertEquals(figure.owner(), new Cell((int) Math.floor(figure.x()), (int) Math.floor(figure.y())));
            assertTrue(positions.add(Math.round(figure.x() * 360) + ":" + Math.round(figure.y() * 360)));
            var base = ForestFootprint.base(figure.x(), figure.y(), figure.scale());
            for (int y = (int) Math.floor(base.top()); y < (int) Math.ceil(base.bottom()); y++) {
                for (int x = (int) Math.floor(base.left()); x < (int) Math.ceil(base.right()); x++) {
                    var cell = new Cell(x, y);
                    assertTrue(map.contains(cell));
                    assertEquals(Terrain.FOREST, map.terrain(cell));
                    assertFalse(map.hasBridge(cell));
                    assertTrue(map.objectAt(cell).isEmpty());
                }
            }
        }
    }

    static void verifySpacing(List<VectorFigure> figures) {
        var primary = figures.stream().filter(figure -> !ForestFootprint.sapling(figure)).toList();
        // Независимый полный попарный перебор, без корзин реализации.
        for (int i = 0; i < primary.size(); i++) {
            var a = primary.get(i);
            for (int j = i + 1; j < primary.size(); j++) {
                var b = primary.get(j);
                double d = Math.hypot((a.x() - b.x()) * 36, (a.y() - b.y()) * 36 * 1.22);
                assertTrue(d + 1e-9 >= 4.6 * (a.scale() + b.scale()), "Недопустимо близкие основания");
            }
        }
    }

    static double distance(VectorFigure f, List<RoadSegment> roads) {
        double distance = Double.POSITIVE_INFINITY;
        double x = f.x() * 36;
        double y = f.y() * 36;
        for (var road : roads) {
            double ax = road.from().x() * 36 + 18;
            double ay = road.from().y() * 36 + 18;
            double dx = (road.to().x() - road.from().x()) * 36;
            double dy = (road.to().y() - road.from().y()) * 36;
            double length = dx * dx + dy * dy;
            double t = length == 0 ? 0 : Math.clamp(((x - ax) * dx + (y - ay) * dy) / length, 0, 1);
            distance = Math.min(distance, Math.hypot(x - ax - t * dx, y - ay - t * dy));
        }
        return distance;
    }

    static void verifyFootprint(VectorFigure figure) {
        var b = figure.bounds();
        var crown = TreeCatalog.sample(figure.sample()).bounds(figure.x(), figure.y(), figure.scale(), 0);
        assertTrue(b.left() <= crown.left() && b.top() <= crown.top()
                && b.right() >= crown.right() && b.bottom() >= crown.bottom());
        var shadows = ForestFootprint.shadows(figure);
        assertEquals(ForestFootprint.sapling(figure) ? 0 : ForestFootprint.foreground(figure) ? 3 : 2, shadows.size());
        double aa = 4.0 / 36;
        for (var shadow : shadows) {
            assertTrue(b.left() <= shadow.x() - shadow.rx() - aa && b.top() <= shadow.y() - shadow.ry() - aa
                    && b.right() >= shadow.x() + shadow.rx() + aa && b.bottom() >= shadow.y() + shadow.ry() + aa);
        }
    }

    static List<VectorFigure> blocks(VectorScene scene, boolean reverse) {
        var result = new HashSet<VectorFigure>();
        for (int i = 0; i < 4; i++) {
            int block = reverse ? 3 - i : i;
            int x = block % 2 * 16;
            int y = block / 2 * 16;
            var bounds = new WorldBounds(x, y, x + 16, y + 16);
            var query = scene.query(bounds);
            assertEquals(scene.figures().stream().filter(f -> f.bounds().intersects(bounds)).toList(), query);
            result.addAll(query);
        }
        return result.stream().sorted(VectorFigure.ORDER).toList();
    }

    static long primaryAt(List<VectorFigure> figures, Cell cell) {
        return figures.stream().filter(f -> f.owner().equals(cell) && !ForestFootprint.sapling(f)).count();
    }

    static String fixture() throws IOException {
        try (var input = ForestPlacementTest.class.getResourceAsStream("/forest/placement.tsv")) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).strip();
        }
    }

    static String digest(List<VectorFigure> figures) throws NoSuchAlgorithmException {
        var text = new StringBuilder();
        long saplings = 0;
        for (var f : figures) {
            text.append(f.owner().y() * 64 + f.owner().x()).append(':').append(f.ordinal()).append(':')
                    .append(f.sample()).append(':').append(Math.round(f.x() * 360)).append(':')
                    .append(Math.round(f.y() * 360)).append(':').append(Math.round(f.scale() * 100)).append('\n');
            if (ForestFootprint.sapling(f)) {
                saplings++;
            }
        }
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.toString().getBytes(StandardCharsets.UTF_8)));
        return figures.size() + "\t" + saplings + "\t" + hash;
    }

    static WorldMap oracleMap() {
        var builder = new WorldMapBuilder(64);
        for (var c : List.of(new Cell(2, 2), new Cell(8, 8), new Cell(14, 14), new Cell(15, 15))) {
            builder.terrain(c, Terrain.FOREST);
        }
        for (var c : List.of(new Cell(7, 8), new Cell(9, 8), new Cell(8, 7), new Cell(8, 9))) {
            builder.terrain(c, Terrain.MOUNTAINS);
        }
        clearing(builder);
        for (int y = 20; y <= 24; y++) {
            builder.terrain(new Cell(0, y), Terrain.FOREST);
        }
        return builder.build();
    }

    private static void clearing(WorldMapBuilder builder) {
        for (int y = 20; y <= 28; y++) {
            for (int x = 20; x <= 28; x++) {
                if (x < 23 || x > 25 || y < 23 || y > 25) {
                    builder.terrain(new Cell(x, y), Terrain.FOREST);
                }
            }
        }
    }

    static WorldMap roadMap() {
        var builder = new WorldMapBuilder(64);
        for (int y = 12; y < 21; y++) {
            for (int x = 11; x < 23; x++) {
                builder.terrain(new Cell(x, y), Terrain.FOREST);
            }
        }
        for (int x = 10; x <= 23; x++) {
            builder.road(new Cell(x, 16));
        }
        for (int y = 13; y <= 19; y++) {
            builder.terrain(new Cell(21, y), Terrain.RIVER);
        }
        return builder.terrain(new Cell(16, 15), Terrain.MOUNTAINS)
                .terrain(new Cell(16, 17), Terrain.MOUNTAINS)
                .bridge(new Cell(21, 16))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(17, 18)))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(12, 13))).build();
    }
}
