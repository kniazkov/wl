package com.kniazkov.war.app;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;
import com.kniazkov.war.ui.map.MapPage;
import com.kniazkov.war.ui.map.RasterAssertions;
import com.kniazkov.war.ui.map.RasterDisplay;
import java.awt.EventQueue;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Прежний формат профиля и партии сохраняется при обязательном новом фоне после перезапуска. */
final class MandatoryBackgroundProfileTest {
    @TempDir
    private Path root;

    @Test
    void actualSavedProfileOpensNewBackgroundOnEveryRestartWithoutPersistedMode() throws Exception {
        var preferences = new Preferences("en", false, 100);
        try (var profile = GameProfile.open(root)) {
            profile.store(preferences);
            assertEquals(1, profile.games().create(game()));
        }
        var settings = Files.readAllBytes(root.resolve("settings.json"));
        assertEquals("{\"language\":\"en\",\"fullscreen\":false,\"scale\":100}", Files.readString(
                root.resolve("settings.json")).strip());
        var map = Files.readAllBytes(root.resolve("games/1.map"));
        var position = Files.readAllBytes(root.resolve("games/1.wl"));
        int[] first = open(preferences);
        int[] reopened = open(preferences);
        assertArrayEquals(first, reopened);
        assertArrayEquals(settings, Files.readAllBytes(root.resolve("settings.json")));
        assertArrayEquals(map, Files.readAllBytes(root.resolve("games/1.map")));
        assertArrayEquals(position, Files.readAllBytes(root.resolve("games/1.wl")));
    }

    private int[] open(Preferences preferences) throws Exception {
        try (var profile = GameProfile.open(root); var loader = new MapLoader()) {
            assertEquals(preferences, profile.settings());
            var current = loader.open(profile.games(), 1, SaveFailure::exit).current();
            var panel = new GamePanel();
            var page = new MapPage(1, MapLoader.state(current), command -> {
                throw new AssertionError(command);
            }, () -> { }, panel::refresh, () -> { });
            var raster = new RasterDisplay(panel::repaint);
            var pixels = new AtomicReference<int[]>();
            try {
                EventQueue.invokeAndWait(() -> {
                    panel.configure(profile.settings());
                    panel.setSize(1152, 600);
                    page.useRaster(raster);
                    panel.showPage(page);
                    paint(panel);
                });
                RasterAssertions.ready(raster);
                EventQueue.invokeAndWait(() -> {
                    var image = paint(panel);
                    pixels.set(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()));
                });
                return pixels.get();
            } finally {
                close(raster, page);
            }
        }
    }

    private static void close(RasterDisplay raster, MapPage page) throws Exception {
        EventQueue.invokeAndWait(() -> {
            page.closeGraphics();
            raster.close();
        });
        RasterAssertions.terminated(raster);
    }

    private static BufferedImage paint(GamePanel panel) {
        var image = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB);
        var pen = image.createGraphics();
        try {
            panel.paint(pen);
        } finally {
            pen.dispose();
        }
        return image;
    }

    private static GameState game() {
        var home = new Cell(3, 3);
        var enemy = new Cell(28, 28);
        var type = UnitCatalog.V1.spearman();
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, home))
                .place(new MapObject(MapObject.Type.CASTLE, enemy)).build();
        var spec = new CastleSpec(35, List.of(type));
        var world = new WorldState(map, Map.of(home, CastleState.starting(spec, Side.RED),
                enemy, CastleState.starting(spec, Side.BLUE)));
        var ready = GameState.start(world, Side.RED, 17).settle(Side.RED).settle(Side.BLUE).refreshMovement();
        while (ready.turn().phase() == TurnPhase.ASSESSMENT) {
            ready = ready.finishAssessment(ready.turn().side().orElseThrow());
        }
        return ready;
    }
}
