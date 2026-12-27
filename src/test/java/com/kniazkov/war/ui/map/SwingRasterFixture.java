package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockPosition;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterSource;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorScene;
import java.awt.Color;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SwingRasterFixture {
    static final int SIZE = 64;
    static final int WIDTH = 160;
    static final int HEIGHT = 96;
    static final RasterPadding PADDING = new RasterPadding(0, 2);
    static final Color OUTSIDE = Color.MAGENTA;
    static final Color VECTOR = new Color(0xE4B05B);

    private final WorldMap map;
    private final AtomicInteger prepared = new AtomicInteger();
    private final AtomicInteger paints = new AtomicInteger();
    private final AtomicInteger fallbacks = new AtomicInteger();
    private final BlockingQueue<BlockPosition> started = new LinkedBlockingQueue<>();
    private final ConcurrentHashMap<BlockPosition, CountDownLatch> held = new ConcurrentHashMap<>();

    SwingRasterFixture(Terrain terrain) {
        var builder = new WorldMapBuilder(SIZE);
        for (int x = 0; x < SIZE; x++) {
            builder.terrain(new Cell(x, 8), terrain);
            builder.road(new Cell(x, 8));
        }
        map = builder.build();
    }

    MapBackground fallback() {
        var classic = new ClassicBackground(map, RoadSegment.on(map));
        return (g, visible) -> {
            assertTrue(EventQueue.isDispatchThread());
            fallbacks.incrementAndGet();
            classic.draw(g, visible);
        };
    }

    MapBackground classic() {
        return new ClassicBackground(map, RoadSegment.on(map));
    }

    RasterSource source(Color color) {
        return new RasterSource(SIZE, variant -> {
            assertFalse(EventQueue.isDispatchThread());
            prepared.incrementAndGet();
            var scene = new VectorScene(new LandscapeGeometry(map), List.of());
            return new PreparedRaster(scene, controlled(color), PADDING);
        });
    }

    BlockRasterizer reference(Color color) {
        return new BlockRasterizer(new VectorScene(new LandscapeGeometry(map), List.of()), solid(color), PADDING);
    }

    private ScenePainter controlled(Color color) {
        return (g, geometry, area, figures) -> {
            assertFalse(EventQueue.isDispatchThread());
            paints.incrementAndGet();
            var position = new BlockPosition((int) Math.round(area.left() / 16),
                    (int) Math.round(area.top() / 16));
            started.add(position);
            var gate = held.get(position);
            if (gate != null) {
                awaitIgnoringInterrupt(gate);
            }
            solid(color).draw(g, geometry, area, figures);
        };
    }

    private static ScenePainter solid(Color color) {
        return (g, geometry, area, figures) -> {
            g.setColor(color);
            g.fill(new Rectangle2D.Double(0, 0, geometry.size(), geometry.size()));
            g.setColor(color.darker());
            for (int y = Math.max(0, (int) area.top()); y < Math.min(geometry.size(), area.bottom()); y++) {
                for (int x = Math.max(0, (int) area.left()); x < Math.min(geometry.size(), area.right()); x++) {
                    g.fill(new Rectangle2D.Double(x + 0.2, y + 0.3, 0.3, 0.4));
                }
            }
        };
    }

    void hold(BlockPosition position) {
        held.put(position, new CountDownLatch(1));
    }

    void release(BlockPosition position) {
        held.get(position).countDown();
    }

    void releaseAll() {
        held.values().forEach(CountDownLatch::countDown);
    }

    BlockPosition started() throws InterruptedException {
        var position = started.poll(10, TimeUnit.SECONDS);
        assertNotNull(position, "Не началась ожидаемая работа");
        return position;
    }

    int prepared() {
        return prepared.get();
    }

    int paints() {
        return paints.get();
    }

    int fallbacks() {
        return fallbacks.get();
    }

    static Camera camera(Cell center) {
        var camera = new Camera(SIZE, center);
        camera.fit(WIDTH, HEIGHT);
        return camera;
    }

    static BufferedImage frame(MapBackground background, Camera camera, double os, double ratio) {
        var image = new BufferedImage((int) Math.ceil(WIDTH * os * ratio) + 8,
                (int) Math.ceil(HEIGHT * os * ratio) + 8, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setColor(OUTSIDE);
            g.fillRect(0, 0, image.getWidth(), image.getHeight());
            g.translate(0.37, 0.29);
            g.scale(os, os);
            g.scale(ratio, ratio);
            g.clip(new Rectangle(0, 0, WIDTH, HEIGHT));
            g.translate(camera.left(), camera.top());
            draw(background, camera, g);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void draw(MapBackground background, Camera camera, Graphics2D g) {
        var transform = g.getTransform();
        var clip = g.getClipBounds();
        var color = g.getColor();
        var hints = g.getRenderingHints();
        var visible = camera.visible();
        background.draw(g, visible);
        assertEquals(transform, g.getTransform());
        assertEquals(clip, g.getClipBounds());
        assertEquals(color, g.getColor());
        assertEquals(hints, g.getRenderingHints());
        assertEquals(camera.visible(), visible);
    }

    static void same(BufferedImage left, BufferedImage right) {
        assertEquals(left.getWidth(), right.getWidth());
        assertEquals(left.getHeight(), right.getHeight());
        assertArrayEquals(left.getRGB(0, 0, left.getWidth(), left.getHeight(), null, 0, left.getWidth()),
                right.getRGB(0, 0, right.getWidth(), right.getHeight(), null, 0, right.getWidth()));
    }

    static <T> T edt(Supplier<T> action) throws Exception {
        var value = new AtomicReference<T>();
        EventQueue.invokeAndWait(() -> value.set(action.get()));
        return value.get();
    }

    static void eventually(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(1);
        }
        assertTrue(condition.getAsBoolean());
    }

    static void awaitIgnoringInterrupt(CountDownLatch gate) {
        boolean done = false;
        while (!done) {
            try {
                done = gate.await(10, TimeUnit.SECONDS);
                if (!done) {
                    throw new IllegalStateException("Тест не освободил работу");
                }
            } catch (InterruptedException failure) {
                done = false;
            }
        }
    }
}
