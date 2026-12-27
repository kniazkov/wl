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
import java.awt.EventQueue;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальные Desktop, MapLoader, Match и GamePanel на открытии и новом открытии сохранения. */
@Timeout(30)
final class DesktopRasterTest {
    @TempDir
    Path root;

    @Test
    void openingAndReopeningDefaultToClassicAndCloseDuringRasterWithoutSaving() throws Exception {
        try (var profile = GameProfile.open(root, StrengthAssessment.NONE)) {
            long number = profile.games().create(game());
            var display = new ProgressTestDisplay();
            var desktop = new Desktop(display, profile);
            var panel = display.panel();
            try {
                EventQueue.invokeAndWait(() -> {
                    panel.setSize(1152, 600);
                    desktop.open(number);
                });
                awaitClassic(panel);
                var map = Files.readAllBytes(root.resolve("games/1.map"));
                var position = Files.readAllBytes(root.resolve("games/1.wl"));
                EventQueue.invokeAndWait(() -> {
                    toggle(panel);
                    assertEquals(Ink.GOLD.getRGB(), color(panel));
                    desktop.open(number);
                });
                awaitClassic(panel);
                EventQueue.invokeAndWait(() -> {
                    toggle(panel);
                    assertEquals(Ink.GOLD.getRGB(), color(panel));
                    desktop.close();
                });
                display.disposed.get(10, TimeUnit.SECONDS);
                assertArrayEquals(map, Files.readAllBytes(root.resolve("games/1.map")));
                assertArrayEquals(position, Files.readAllBytes(root.resolve("games/1.wl")));
            } finally {
                EventQueue.invokeAndWait(desktop::close);
                display.disposed.get(10, TimeUnit.SECONDS);
            }
        }
    }

    private static void awaitClassic(GamePanel panel) throws Exception {
        var value = new AtomicInteger();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        do {
            EventQueue.invokeAndWait(() -> value.set(color(panel)));
            if (value.get() == Ink.PANEL.getRGB()) {
                return;
            }
            TimeUnit.MILLISECONDS.sleep(5);
        } while (System.nanoTime() < deadline);
        assertTrue(value.get() == Ink.PANEL.getRGB(), "Игровой переключатель не появился");
    }

    private static int color(GamePanel panel) {
        var image = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        return image.getRGB(890, 374);
    }

    private static void toggle(GamePanel panel) {
        color(panel);
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, 0, 0, 1008, 378, 1,
                false, MouseEvent.BUTTON1));
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, 0, 0, 1008, 378, 1,
                false, MouseEvent.BUTTON1));
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_MOVED, 0, 0, 800, 490, 0,
                false, MouseEvent.NOBUTTON));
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
