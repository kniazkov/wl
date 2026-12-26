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
import com.kniazkov.war.storage.DirectoryBusyException;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;
import java.awt.EventQueue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Закрытие окна во время открытия проходит через настоящие файлы, профиль и очередь. */
@Timeout(20)
final class OpeningCloseTest {
    @TempDir
    private Path root;

    @Test
    void closesWhileAssessmentWaitsAndContinuesTheSameRoundAfterRestart() throws Exception {
        var entered = new CompletableFuture<Thread>();
        var finish = new CountDownLatch(1);
        var profile = GameProfile.open(root, position -> {
            entered.complete(Thread.currentThread());
            try {
                finish.await();
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
            // Даже если оценщик вернул результат после сигнала, переход не должен быть записан.
            return Optional.empty();
        });
        try (profile) {
            checkAssessmentClose(profile, finish, entered);
        }
    }

    private void checkAssessmentClose(GameProfile profile, CountDownLatch finish, CompletableFuture<Thread> entered)
            throws Exception {
        long number = profile.games().create(example());
        var display = new TestDisplay();
        var desktop = new Desktop(display, profile);
        try {
            EventQueue.invokeAndWait(() -> desktop.open(number));
            var worker = entered.get(5, TimeUnit.SECONDS);
            byte[] saved = Files.readAllBytes(root.resolve("games/1.wl"));
            byte[] map = Files.readAllBytes(root.resolve("games/1.map"));
            assertThrows(DirectoryBusyException.class, () -> GameProfile.open(root));
            EventQueue.invokeAndWait(desktop::close);
            display.disposed.get(5, TimeUnit.SECONDS);
            worker.join(1000);
            assertFalse(worker.isAlive());
            assertArrayEquals(saved, Files.readAllBytes(root.resolve("games/1.wl")));
            assertArrayEquals(map, Files.readAllBytes(root.resolve("games/1.map")));
            verifyRestart(number);
        } finally {
            finish.countDown();
            EventQueue.invokeAndWait(desktop::close);
            display.disposed.get(5, TimeUnit.SECONDS);
        }
    }

    private void verifyRestart(long number) throws Exception {
        try (var reopened = GameProfile.open(root); var loader = new MapLoader()) {
            try (var queue = reopened.games().open(number, SaveFailure::exit)) {
                assertEquals(TurnPhase.ASSESSMENT, queue.current().game().turn().phase());
            }
            var current = loader.open(reopened.games(), number, SaveFailure::exit).current();
            assertEquals(TurnPhase.ORDERS, current.game().turn().phase());
            assertEquals(1, current.game().turn().round());
            assertFalse(current.forPlayer(Side.RED).strengthHistory().isEmpty());
        }
    }

    @Test
    void cancellationBeforeQueuePublicationDoesNotModifySave() throws Exception {
        try (var profile = GameProfile.open(root); var loader = new MapLoader()) {
            long number = profile.games().create(example());
            var original = Files.readAllBytes(root.resolve("games/1.wl"));
            loader.cancelOpening();
            assertThrows(CancellationException.class, () -> loader.open(profile.games(), number, SaveFailure::exit));
            assertArrayEquals(original, Files.readAllBytes(root.resolve("games/1.wl")));
        }
    }

    @Test
    void closesImmediatelyAfterSubmittingOpen() throws Exception {
        try (var profile = GameProfile.open(root)) {
            long number = profile.games().create(example());
            var display = new TestDisplay();
            var desktop = new Desktop(display, profile);
            EventQueue.invokeAndWait(() -> {
                desktop.open(number);
                desktop.close();
            });
            display.disposed.get(5, TimeUnit.SECONDS);
            try (var reopened = GameProfile.open(root)) {
                assertTrue(reopened.games().list().getFirst().details().isPresent());
            }
        }
    }

    private static GameState example() {
        var red = new Cell(1, 1);
        var blue = new Cell(20, 20);
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, red))
                .place(new MapObject(MapObject.Type.CASTLE, blue)).build();
        var spec = new CastleSpec(35, List.of(UnitCatalog.V1.spearman()));
        var world = new WorldState(map, Map.of(red, CastleState.starting(spec, Side.RED),
                blue, CastleState.starting(spec, Side.BLUE)));
        return GameState.start(world, Side.BLUE, 72);
    }

    private static final class TestDisplay implements Display {
        private final GamePanel panel = new GamePanel();
        private final CompletableFuture<Void> disposed = new CompletableFuture<>();

        @Override
        public GamePanel panel() {
            return panel;
        }

        @Override
        public int limit(boolean fullscreen) {
            return 100;
        }

        @Override
        public void configure(Preferences preferences) {
            panel.configure(preferences);
        }

        @Override
        public void dispose() {
            assertTrue(EventQueue.isDispatchThread());
            disposed.complete(null);
        }
    }
}
