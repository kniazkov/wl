package com.kniazkov.war.app;

import com.kniazkov.war.ai.strength.CachedStrengthAssessment;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.AssessmentProgress;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.core.view.strength.RoundStrength;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.menu.ProgressStatus;
import java.awt.EventQueue;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Настоящий путь открытия от файлов и очереди до отображаемого состояния Swing. */
@Timeout(30)
final class OpeningProgressTest {
    @TempDir
    private Path root;

    @Test
    void firstRoundAndAlreadyOpenedSaveShowOnlyActualStages() throws Exception {
        try (var profile = GameProfile.open(root); var loader = new MapLoader()) {
            long number = profile.games().create(example());
            var events = new ArrayList<ProgressStatus>();
            GameSnapshot snapshot;
            try (var opened = loader.open(profile.games(), number, SaveFailure::exit, events::add)) {
                assertEquals(TurnPhase.ORDERS, opened.current().game().turn().phase());
                assertEquals("progress.read", events.getFirst().stage());
                assertTrue(events.contains(ProgressStatus.counted("progress.payroll", 0, 3)));
                assertTrue(events.contains(ProgressStatus.counted("progress.payroll", 3, 3)));
                assertTrue(events.contains(ProgressStatus.counted("progress.movement", 1, 1)));
                assertTrue(events.contains(ProgressStatus.unknown("progress.savePosition")));
                assertTrue(events.contains(ProgressStatus.counted("progress.assessment", 0, 2)
                        .withAssessment(new AssessmentProgress(0, 3, 1, 1))));
                assertTrue(events.contains(ProgressStatus.counted("progress.assessment", 2, 2)));
                assertEquals(ProgressStatus.unknown("progress.map"), events.getLast());
                snapshot = opened.current().game().snapshot();
            }
            events.clear();
            try (var reopened = loader.open(profile.games(), number, SaveFailure::exit, events::add)) {
                assertEquals(snapshot, reopened.current().game().snapshot());
            }
            assertEquals(List.of(ProgressStatus.unknown("progress.read"), ProgressStatus.unknown("progress.map")),
                    events);
        }
    }

    @Test
    void resumedAssessmentUsesActualOrdinalNotRestartedZero() throws Exception {
        var started = assessment().finishAssessment(Side.ORANGE);
        try (var profile = GameProfile.open(root); var loader = new MapLoader()) {
            long number = profile.games().create(started);
            var events = new ArrayList<ProgressStatus>();
            loader.open(profile.games(), number, SaveFailure::exit, events::add);
            assertEquals(ProgressStatus.counted("progress.assessment", 1, 2), events.get(1));
            assertTrue(events.contains(ProgressStatus.counted("progress.assessment", 2, 2)));
            assertFalse(events.contains(ProgressStatus.counted("progress.assessment", 0, 2)));
        }
    }

    @Test
    void desktopPaintsRealRowsBeforeResultAndClosesWithoutSaving() throws Exception {
        var control = new Controlled();
        try (var profile = GameProfile.open(root, control)) {
            long number = profile.games().create(assessment());
            var display = new ProgressTestDisplay();
            var desktop = new Desktop(display, profile);
            try {
                var saved = Files.readAllBytes(root.resolve("games/1.wl"));
                var map = Files.readAllBytes(root.resolve("games/1.map"));
                EventQueue.invokeAndWait(() -> desktop.open(number));
                var expected = control.entered.get(10, TimeUnit.SECONDS);
                EventQueue.invokeAndWait(() -> {
                    assertEquals(ProgressStatus.counted("progress.assessment", 0, 2).withAssessment(expected),
                            desktop.openingProgress());
                    paint(display.panel());
                    desktop.close();
                });
                display.disposed.get(10, TimeUnit.SECONDS);
                assertArrayEquals(saved, Files.readAllBytes(root.resolve("games/1.wl")));
                assertArrayEquals(map, Files.readAllBytes(root.resolve("games/1.map")));
                try (var reopened = GameProfile.open(root); var queue = reopened.games().open(number,
                        SaveFailure::exit)) {
                    assertEquals(TurnPhase.ASSESSMENT, queue.current().game().turn().phase());
                }
            } finally {
                control.release.countDown();
                EventQueue.invokeAndWait(desktop::close);
                display.disposed.get(10, TimeUnit.SECONDS);
            }
        }
    }

    @Test
    void failedOpeningDropsOldProgressAndReopensAtTheSameStage() throws Exception {
        var attempts = new AtomicInteger();
        var control = new Controlled();
        StrengthAssessment flaky = new StrengthAssessment() {
            @Override
            public Optional<RoundStrength> assess(PlayerPosition position) {
                return control.assess(position);
            }

            @Override
            public Optional<RoundStrength> assess(PlayerPosition position, Consumer<AssessmentProgress> progress) {
                if (attempts.incrementAndGet() == 1) {
                    progress.accept(new AssessmentProgress(0, 3, 0, 1));
                    throw new IllegalStateException("Тестовая ошибка оценки");
                }
                return control.assess(position, progress);
            }
        };
        try (var profile = GameProfile.open(root, flaky)) {
            long number = profile.games().create(assessment());
            var display = new ProgressTestDisplay();
            var desktop = new Desktop(display, profile);
            try {
                EventQueue.invokeAndWait(() -> desktop.open(number));
                awaitFailure(desktop);
                EventQueue.invokeAndWait(() -> desktop.open(number));
                var expected = control.entered.get(10, TimeUnit.SECONDS);
                EventQueue.invokeAndWait(() -> {
                    assertEquals(ProgressStatus.counted("progress.assessment", 0, 2).withAssessment(expected),
                            desktop.openingProgress());
                    paint(display.panel());
                    desktop.close();
                });
            } finally {
                control.release.countDown();
                EventQueue.invokeAndWait(desktop::close);
                display.disposed.get(10, TimeUnit.SECONDS);
            }
        }
    }

    private static void awaitFailure(Desktop desktop) throws Exception {
        for (int trial = 0; trial < 100; trial++) {
            var status = new CompletableFuture<ProgressStatus>();
            EventQueue.invokeAndWait(() -> status.complete(desktop.openingProgress()));
            if (status.get() == null) {
                return;
            }
            Thread.sleep(20);
        }
        EventQueue.invokeAndWait(() -> assertNull(desktop.openingProgress()));
    }

    private static void paint(GamePanel panel) {
        panel.setSize(1152, 600);
        var image = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            panel.paint(graphics);
            assertEquals(Ink.NIGHT.getRGB(), image.getRGB(10, 10));
            assertEquals(Ink.GOLD.getRGB(), image.getRGB(570, 424));
        } finally {
            graphics.dispose();
        }
    }

    private static GameState assessment() {
        var game = example();
        for (var side : List.of(Side.RED, Side.ORANGE, Side.YELLOW)) {
            game = game.settle(side);
        }
        return game.refreshMovement();
    }

    private static GameState example() {
        var map = new WorldMapBuilder(64);
        var towns = new HashMap<Cell, CastleState>();
        var spec = new CastleSpec(35, List.of(UnitCatalog.V1.spearman()));
        for (var side : List.of(Side.RED, Side.ORANGE, Side.YELLOW)) {
            var cell = new Cell(2 + side.ordinal() * 6, 4);
            map.place(new MapObject(MapObject.Type.CASTLE, cell));
            towns.put(cell, CastleState.starting(spec, side));
        }
        var world = new WorldState(map.build(), towns);
        for (var side : List.of(Side.RED, Side.ORANGE, Side.YELLOW)) {
            world = world.troops().add(UnitCatalog.V1.spearman(), side, new Cell(2 + side.ordinal() * 6, 4))
                    .state();
        }
        return GameState.start(world, Side.RED, 19);
    }

    private static final class Controlled implements StrengthAssessment {
        private final CachedStrengthAssessment delegate = new CachedStrengthAssessment();
        private final CompletableFuture<AssessmentProgress> entered = new CompletableFuture<>();
        private final CountDownLatch release = new CountDownLatch(1);

        @Override
        public Optional<RoundStrength> assess(PlayerPosition position) {
            return delegate.assess(position);
        }

        @Override
        public Optional<RoundStrength> assess(PlayerPosition position, Consumer<AssessmentProgress> progress) {
            return delegate.assess(position, event -> {
                progress.accept(event);
                if (event.fighters() > 0 && entered.complete(event)) {
                    try {
                        release.await();
                    } catch (InterruptedException stopped) {
                        Thread.currentThread().interrupt();
                    }
                }
            });
        }
    }

}
