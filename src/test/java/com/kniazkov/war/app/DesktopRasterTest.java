package com.kniazkov.war.app;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.map.RasterAssertions;
import com.kniazkov.war.ui.map.RasterDisplay;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.EventQueue;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Реальные Desktop, MapLoader, Match и GamePanel на открытии и новом открытии сохранения. */
@Timeout(30)
final class DesktopRasterTest {
    @TempDir
    Path root;

    private RasterDisplay raster;

    @Test
    void openingAndReopeningAlwaysUseNewAndCloseDuringRasterWithoutSaving() throws Exception {
        try (var profile = GameProfile.open(root, StrengthAssessment.NONE)) {
            long number = profile.games().create(game());
            var display = new ProgressTestDisplay();
            var desktop = new Desktop(display, profile);
            var panel = display.panel();
            raster = ownedRaster(desktop);
            try {
                EventQueue.invokeAndWait(() -> {
                    panel.setSize(1152, 600);
                    desktop.open(number);
                });
                var first = await(panel, image -> RasterAssertions.settled(raster), () -> { });
                var map = Files.readAllBytes(root.resolve("games/1.map"));
                var position = Files.readAllBytes(root.resolve("games/1.wl"));
                EventQueue.invokeAndWait(() -> {
                    absentButton(panel, first);
                    desktop.open(number);
                });
                // Закрываем именно холодный новый фон, не запуская его кнопкой.
                await(panel, image -> RasterAssertions.cold(raster), () -> desktop.open(number));
                var reopened = await(panel, image -> RasterAssertions.settled(raster), () -> { });
                assertArrayEquals(pixels(first), pixels(reopened));
                EventQueue.invokeAndWait(() -> {
                    absentButton(panel, reopened);
                    desktop.open(number);
                });
                await(panel, image -> RasterAssertions.cold(raster), desktop::close);
                display.disposed.get(10, TimeUnit.SECONDS);
                RasterAssertions.terminated(raster);
                assertArrayEquals(map, Files.readAllBytes(root.resolve("games/1.map")));
                assertArrayEquals(position, Files.readAllBytes(root.resolve("games/1.wl")));
            } finally {
                EventQueue.invokeAndWait(desktop::close);
                display.disposed.get(10, TimeUnit.SECONDS);
            }
        }
    }

    private static RasterDisplay ownedRaster(Desktop desktop) throws ReflectiveOperationException {
        // Только контроль внутреннего исполнителя настоящего Desktop, не его подмена.
        var field = Desktop.class.getDeclaredField("raster");
        field.setAccessible(true);
        return (RasterDisplay) field.get(desktop);
    }

    private static BufferedImage await(GamePanel panel, Predicate<BufferedImage> ready, Runnable action)
            throws Exception {
        var result = new AtomicReference<BufferedImage>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        do {
            EventQueue.invokeAndWait(() -> {
                var image = paint(panel);
                // Белая рамка миникарты отличает настоящую карту от экрана загрузки.
                if (image.getRGB(880, 16) == Color.WHITE.getRGB() && ready.test(image)) {
                    result.set(image);
                    action.run();
                }
            });
            if (result.get() != null) {
                return result.get();
            }
            TimeUnit.MILLISECONDS.sleep(5);
        } while (System.nanoTime() < deadline);
        assertNotNull(result.get(), "Карта не достигла ожидаемой фазы нового фона");
        return result.get();
    }

    private static BufferedImage paint(GamePanel panel) {
        var image = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, 1152, 600, null, 0, 1152);
    }

    private static void absentButton(GamePanel panel, BufferedImage expected) {
        assertEquals(Ink.NIGHT.getRGB(), expected.getRGB(890, 374));
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_MOVED, 0, 0, 1008, 378, 0,
                false, MouseEvent.NOBUTTON));
        assertEquals(Cursor.DEFAULT_CURSOR, panel.getCursor().getType());
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, 0, 0, 1008, 378, 1,
                false, MouseEvent.BUTTON1));
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, 0, 0, 1008, 378, 1,
                false, MouseEvent.BUTTON1));
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_MOVED, 0, 0, 800, 490, 0,
                false, MouseEvent.NOBUTTON));
        assertArrayEquals(pixels(expected), pixels(paint(panel)));
    }

    private static GameState game() {
        var red = new Cell(3, 3);
        var blue = new Cell(28, 28);
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, red))
                .place(new MapObject(MapObject.Type.CASTLE, blue)).build();
        var unit = UnitCatalog.V1.spearman();
        var spec = new CastleSpec(35, List.of(unit));
        var world = new WorldState(map, Map.of(red, CastleState.starting(spec, Side.RED),
                blue, CastleState.starting(spec, Side.BLUE)));
        return GameState.start(world.troops().add(unit, Side.RED, new Cell(6, 3)).state(), Side.RED, 17);
    }
}
