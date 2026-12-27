package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.March;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import com.kniazkov.war.ui.desk.Ink;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ui.map.Camera.TILE;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Попиксельный эталон прежней карты и граница между географией и текущей расстановкой. */
final class BackgroundTest {
    private static final Cell HOME = new Cell(28, 28);
    private static final Cell OTHER = new Cell(62, 62);
    private static final Cell ENEMY = new Cell(2, 2);
    private static final Cell FIELD = new Cell(30, 30);
    private static final Cell DESTINATION = new Cell(31, 30);
    private static final Cell CENTER = new Cell(32, 31);
    private static final Rectangle AREA = new Rectangle(0, 0, 401, 287);
    private static final Color GROUND = new Color(0xB06A98);

    @Test
    void exactLegacyPixelsAtCenterAllCornersAndFractionalCameraIncludingScaledClip() {
        var world = fixture().troops().add(UnitCatalog.V1.knight(), Side.RED, FIELD).state();
        var view = new PositionInspection(world, Side.RED);
        var roads = RoadSegment.on(view.map());
        var before = new LegacyLandscape(view, roads);
        var after = new Landscape(view, roads);
        var camera = camera();
        for (var center : List.of(CENTER, new Cell(0, 0), new Cell(63, 0),
                new Cell(0, 63), new Cell(63, 63))) {
            camera.move(center);
            same(render(before::draw, camera, HOME, 1), render(after::draw, camera, HOME, 1));
        }
        camera.move(CENTER);
        camera.drag(13, -17);
        for (int scale : List.of(1, 2)) {
            same(render(before::draw, camera, FIELD, scale), render(after::draw, camera, FIELD, scale));
        }
    }

    @Test
    void roadThatStartsOutsideTheFrameIsNotClippedUntilTheSharedCameraClip() {
        var view = new PositionInspection(fixture(), Side.RED);
        var roads = RoadSegment.on(view.map());
        var camera = camera();
        var old = new LegacyLandscape(view, roads);
        var current = new Landscape(view, roads);
        var a = exact(old::draw, camera, HOME);
        var b = exact(current::draw, camera, HOME);
        same(a, b);
        assertTrue(roads.stream().anyMatch(road -> road.from().y() == CENTER.y()
                && road.from().x() * TILE + TILE / 2 + camera.left() < 0
                && road.to().x() * TILE + TILE / 2 + camera.left() >= 0));
        int y = CENTER.y() * TILE + TILE / 2 + camera.top();
        assertEquals(new Color(0xFFDA92).getRGB(), b.getRGB(0, y));
        int bridgeX = CENTER.x() * TILE + TILE / 2 + camera.left();
        assertEquals(new Color(0xFFDA92).getRGB(), b.getRGB(bridgeX, y));
    }

    @Test
    void injectedBackgroundKeepsOnlyGeometryAcrossArmyOwnerAndSelectionUpdates() {
        var added = fixture().troops().add(UnitCatalog.V1.knight(), Side.RED, FIELD);
        var before = new PositionInspection(added.state(), Side.RED);
        var geometry = before.map();
        var background = new DirtyBackground();
        var landscape = new Landscape(before, background);
        var reference = new Landscape(before, BackgroundTest::solid);
        var camera = camera();
        same(render(reference::draw, camera, HOME, 1), render(landscape::draw, camera, HOME, 1));
        var old = exact(landscape::draw, camera, HOME);
        var moved = new March(added.state()).arrive(Side.RED, Set.of(added.id()), DESTINATION)
                .withCastleOwner(HOME, Side.BLUE);
        var next = new PositionInspection(moved, Side.RED);
        assertSame(geometry, next.map());
        landscape.update(next);
        reference.update(next);
        var changed = exact(landscape::draw, camera, DESTINATION);
        same(exact(reference::draw, camera, DESTINATION), changed);
        // Старый значок исчезает, новый принадлежит тому же отряду, цвет флага изменяется.
        assertNotEquals(pixel(old, camera, FIELD, 12, 22), pixel(changed, camera, FIELD, 12, 22));
        assertEquals(GROUND.getRGB(), pixel(changed, camera, FIELD, 12, 22));
        assertNotEquals(pixel(old, camera, HOME, 42, 9), pixel(changed, camera, HOME, 42, 9));
        var selection = exact(landscape::draw, camera, HOME);
        assertNotEquals(pixel(changed, camera, DESTINATION, 16, 1),
                pixel(selection, camera, DESTINATION, 16, 1));
        assertEquals(4, background.calls);
        assertArrayEquals(new Object[] {camera.visible(), camera.visible(), camera.visible(), camera.visible()},
                background.seen.toArray());
    }

    private static Camera camera() {
        var camera = new Camera(64, CENTER);
        camera.fit(AREA.width, AREA.height);
        return camera;
    }

    private static WorldState fixture() {
        var builder = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, OTHER)).place(new MapObject(MapObject.Type.CASTLE, ENEMY));
        for (int i = 0; i < 64; i++) {
            builder.terrain(new Cell(32, i), Terrain.RIVER);
            builder.road(new Cell(i, CENTER.y()));
        }
        builder.bridge(CENTER).terrain(new Cell(33, 30), Terrain.WATER)
                .terrain(new Cell(31, 29), Terrain.FOREST).terrain(new Cell(34, 29), Terrain.HILLS)
                .terrain(new Cell(35, 29), Terrain.SWAMP).terrain(new Cell(36, 29), Terrain.MOUNTAINS);
        var spec = new CastleSpec(35, List.of(UnitCatalog.V1.spearman()));
        return new WorldState(builder.build(), Map.of(HOME, CastleState.starting(spec, Side.RED),
                OTHER, CastleState.starting(spec, Side.RED), ENEMY, CastleState.starting(spec, Side.BLUE)));
    }

    private static BufferedImage render(Painter painter, Camera camera, Cell selected, int scale) {
        var image = new BufferedImage(430 * scale, 320 * scale, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            g.setColor(Color.CYAN);
            g.fillRect(0, 0, image.getWidth(), image.getHeight());
            g.scale(scale, scale);
            g.translate(7, 9);
            g.clip(new Rectangle(2, 4, 395, 281));
            g.setStroke(new BasicStroke(7));
            Ink.smooth(g);
            var transform = g.getTransform();
            var clip = g.getClipBounds();
            var hints = g.getRenderingHints();
            var stroke = g.getStroke();
            painter.draw(g, camera, AREA, selected);
            assertEquals(transform, g.getTransform());
            assertEquals(clip, g.getClipBounds());
            assertEquals(hints, g.getRenderingHints());
            assertEquals(stroke, g.getStroke());
            assertEquals(Color.CYAN, g.getColor());
            assertEquals(AlphaComposite.SrcOver, g.getComposite());
        } finally {
            g.dispose();
        }
        return image;
    }

    private static BufferedImage exact(Painter painter, Camera camera, Cell selected) {
        var image = new BufferedImage(AREA.width, AREA.height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            Ink.smooth(g);
            painter.draw(g, camera, AREA, selected);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static int pixel(BufferedImage image, Camera camera, Cell cell, int dx, int dy) {
        return image.getRGB(cell.x() * TILE + camera.left() + dx, cell.y() * TILE + camera.top() + dy);
    }

    private static void same(BufferedImage before, BufferedImage after) {
        assertArrayEquals(before.getRGB(0, 0, before.getWidth(), before.getHeight(), null, 0, before.getWidth()),
                after.getRGB(0, 0, after.getWidth(), after.getHeight(), null, 0, after.getWidth()));
    }

    private static void solid(Graphics2D g, Rectangle visible) {
        g.setColor(GROUND);
        g.fillRect(visible.x * TILE, visible.y * TILE, visible.width * TILE, visible.height * TILE);
    }

    @FunctionalInterface
    private interface Painter {
        void draw(Graphics2D g, Camera camera, Rectangle area, Cell selected);
    }

    private static final class DirtyBackground implements MapBackground {
        private final java.util.ArrayList<Rectangle> seen = new java.util.ArrayList<>();
        private int calls;

        @Override
        public void draw(Graphics2D g, Rectangle visible) {
            calls++;
            seen.add(new Rectangle(visible));
            solid(g, visible);
            // Ошибочное изменение пера фона не должно влиять на отметки других слоёв.
            visible.setBounds(0, 0, 0, 0);
            g.translate(9000, 9000);
            g.setClip(0, 0, 1, 1);
            g.setStroke(new BasicStroke(20));
            g.setComposite(AlphaComposite.Clear);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        }
    }
}
