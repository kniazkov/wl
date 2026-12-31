package com.kniazkov.war.app;

import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.generation.balance.BalancePlan;
import com.kniazkov.war.generation.balance.BalanceResult;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;
import com.kniazkov.war.ui.desk.Words;
import com.kniazkov.war.ui.map.MapPage;
import com.kniazkov.war.ui.map.RasterAssertions;
import com.kniazkov.war.ui.map.RasterDisplay;
import java.awt.EventQueue;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

final class FirstGameTest {
    @TempDir
    private Path root;

    private GameState example() {
        var options = new MapOptions(MapOptions.Size.SMALL, Geography.MAINLAND, TerrainShares.DEFAULT,
                Density.MEDIUM, Density.MEDIUM);
        var settings = new NewGame(options, Side.BLUE, List.of(Side.BLUE, Side.RED));
        var result = new BalancePlan(settings, 41).generate();
        return GeneratedGame.start(assertInstanceOf(BalanceResult.Selected.class, result), 19);
    }

    @Test
    void bluePlayerOpensRedTurnWithoutRepeatingTheFirstPayroll() throws Exception {
        try (var profile = GameProfile.open(root)) {
            var games = profile.games();
            long number = games.create(example());
            assertEquals(1, games.list().getFirst().details().orElseThrow().sequence());
            MapPage page;
            try (var loader = new MapLoader()) {
                var opened = loader.open(games, number, SaveFailure::exit).current();
                page = new MapPage(number, MapLoader.state(opened), request -> { },
                        () -> { }, () -> { }, () -> { });
            }
            var position = Files.readAllBytes(root.resolve("games/1.wl"));
            var geography = Files.readAllBytes(root.resolve("games/1.map"));
            try (var queue = games.open(number, SaveFailure::exit)) {
                assertEquals(TurnPhase.ORDERS, queue.current().game().turn().phase());
                assertEquals(Side.RED, queue.current().game().turn().side().orElseThrow());
                assertEquals(Side.BLUE, queue.current().game().snapshot().human().orElseThrow());
                assertAssessment(queue.current());
            }
            paintOnce(page);
            try (var loader = new MapLoader()) {
                loader.open(games, number, SaveFailure::exit);
            }
            assertArrayEquals(position, Files.readAllBytes(root.resolve("games/1.wl")));
            assertArrayEquals(geography, Files.readAllBytes(root.resolve("games/1.map")));
        }
    }

    private static void paintOnce(MapPage page) throws Exception {
        var raster = new AtomicReference<RasterDisplay>();
        EventQueue.invokeAndWait(() -> {
            var panel = new GamePanel();
            panel.setSize(1152, 600);
            raster.set(new RasterDisplay(panel::repaint));
            page.useRaster(raster.get());
            panel.showPage(page);
            var g = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB).createGraphics();
            try {
                panel.paint(g);
            } finally {
                g.dispose();
                page.closeGraphics();
                raster.get().close();
            }
        });
        RasterAssertions.terminated(raster.get());
    }

    private static void assertAssessment(SessionPosition current) {
        var history = current.forPlayer(Side.RED).strengthHistory();
        assertEquals(1, history.size());
        assertEquals(1, history.get(1).round());
        assertEquals(Set.of(Side.RED, Side.BLUE), history.get(1).sides().keySet());
        assertEquals(0, current.forPlayer(Side.BLUE).strengthHistory().size());
    }

    @Test
    void firstEventWinsEvenIfAnOldTaskCompletesTwice() throws Exception {
        var game = example();
        var saved = new AtomicInteger();
        EventQueue.invokeAndWait(() -> {
            var panel = new GamePanel();
            var words = new Words("ru");
            var cancelled = new Creation(panel, sheet -> { }, words, state -> saved.incrementAndGet());
            cancelled.cancel();
            cancelled.accept(game);
            assertEquals(0, saved.get());
            var accepted = new Creation(panel, sheet -> { }, words, state -> saved.incrementAndGet());
            accepted.accept(game);
            accepted.cancel();
            accepted.accept(game);
            assertEquals(1, saved.get());
        });
    }

    @Test
    void corruptSettingsResetOnlyTheDisplay() throws IOException {
        var options = new Preferences("en", true, 175);
        try (var profile = GameProfile.open(root)) {
            assertEquals(Preferences.DEFAULT, profile.settings());
            profile.games().create(example());
            profile.store(options);
        }
        try (var profile = GameProfile.open(root)) {
            assertEquals(options, profile.settings());
            Files.writeString(root.resolve("settings.json"), "{");
            assertEquals(Preferences.DEFAULT, profile.settings());
            assertEquals(1, profile.games().list().size());
        }
    }
}
