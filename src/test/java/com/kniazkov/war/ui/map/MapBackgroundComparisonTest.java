package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import com.kniazkov.war.ui.desk.Words;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.ui.map.SwingRasterFixture.edt;
import static com.kniazkov.war.ui.map.SwingRasterFixture.eventually;
import static com.kniazkov.war.ui.map.SwingRasterFixture.same;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapBackgroundComparisonTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-27T12:00:00Z"), ZoneOffset.UTC);
    private static final int LIMIT = 16 * 1024 * 1024;

    @TempDir
    Path root;

    @Test
    void realGamePanelSwitchPreservesSelectionCameraMiniAndCommand() throws Exception {
        var control = play(root.resolve("classic"), false, false);
        var comparison = play(root.resolve("comparison"), true, false);
        assertArrayEquals(control.map(), comparison.map());
        assertArrayEquals(control.position(), comparison.position());
        assertEquals(control.snapshot(), comparison.snapshot());
    }

    @Test
    void realMountainsDoNotChangeGamePanelCommandsRoutesMinimapOrSavedBytes() throws Exception {
        var control = play(root.resolve("mountain-classic"), false, true);
        var comparison = play(root.resolve("mountain-comparison"), true, true);
        assertArrayEquals(control.map(), comparison.map());
        assertArrayEquals(control.position(), comparison.position());
        assertEquals(control.snapshot(), comparison.snapshot());
    }

    @Test
    void realForestStackRoutesMinimapAndSavedBytesStayIndependentOfBackground() throws Exception {
        var control = play(root.resolve("forest-classic"), false, true, true);
        var comparison = play(root.resolve("forest-comparison"), true, true, true);
        assertArrayEquals(control.map(), comparison.map());
        assertArrayEquals(control.position(), comparison.position());
        assertEquals(control.snapshot(), comparison.snapshot());
    }

    private Played play(Path directory, boolean vector, boolean mountains) throws Exception {
        return play(directory, vector, mountains, false);
    }

    private Played play(Path directory, boolean vector, boolean mountains, boolean forest) throws Exception {
        try (var files = GameDirectory.open(directory)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            long number = games.create(ComparisonGameFixture.game(Optional.of(Side.RED), mountains, forest));
            try (var queue = games.open(number, SaveFailure::exit)) {
                playOne(queue, files, number, vector, mountains);
            }
            try (var reopened = games.open(number, SaveFailure::exit)) {
                var snapshot = reopened.current().game().snapshot();
                return new Played(files.readMap(number, LIMIT), files.readPosition(number, LIMIT), snapshot);
            }
        }
    }

    private static void playOne(CommandQueue queue, GameDirectory files, long number,
                                boolean vector, boolean mountains) throws Exception {
        var initial = queue.current();
        var before = files.readPosition(number, LIMIT);
        var page = edt(() -> new ComparisonGameFixture(initial, vector ? "ru" : "en"));
        try {
            edt(() -> {
                page.selectAndPan();
                return null;
            });
            if (vector) {
                compareModes(page, mountains);
                assertArrayEquals(before, files.readPosition(number, LIMIT));
            }
            edt(() -> {
                page.click(280, 157);
                return null;
            });
            var unit = initial.screen().inspection().ownStack(ComparisonGameFixture.FIELD)
                    .orElseThrow().units().getFirst();
            var move = new FieldCommand.MoveTo(Set.of(unit.id()), new Cell(9, 5));
            assertEquals(List.of(new CommandRequest(initial.key(Side.RED), move)), page.sent());
            assertTrue(queue.commands(Side.RED).submit(page.sent().getFirst()).toCompletableFuture()
                    .get(10, TimeUnit.SECONDS).changed());
            var next = queue.current();
            assertSame(initial.screen().inspection().map(), next.screen().inspection().map());
            update(page, next, vector);
            assertTrue(queue.commands(Side.RED).submit(new CommandRequest(next.key(Side.RED), EndTurn.INSTANCE))
                    .toCompletableFuture().get(10, TimeUnit.SECONDS).changed());
        } finally {
            page.close();
        }
    }

    private static void compareModes(ComparisonGameFixture page, boolean mountains) throws Exception {
        var classic = edt(page::paint);
        assertEquals(0, page.raster().usedBytes());
        edt(() -> {
            page.toggle();
            return null;
        });
        awaitBackground(page, mountains);
        long bytes = page.raster().usedBytes();
        assertTrue(bytes > 0);
        assertEquals(0, page.raster().reservedBytes());
        var vector = edt(page::paint);
        same(vector, edt(page::paint));
        assertEquals(bytes, page.raster().usedBytes());
        assertEquals(0, page.raster().activeCount());
        // Миникарта, её режим и панель выбранного стека совпадают в обоих путях.
        cropSame(classic, vector, 880, 16, 256, 346);
        cropSame(classic, vector, 0, 504, 864, 96);
        assertNotEquals(classic.getRGB(890, 374), vector.getRGB(890, 374));
        edt(() -> {
            page.toggle();
            return null;
        });
        same(classic, edt(page::paint));
        assertEquals(0, page.raster().usedBytes());
        assertTrue(page.sent().isEmpty());
        edt(() -> {
            page.toggle();
            return null;
        });
        awaitBackground(page, mountains);
    }

    private static void awaitBackground(ComparisonGameFixture page, boolean mountains) throws InterruptedException {
        if (!mountains) {
            eventually(() -> page.raster().activeCount() == 0);
            return;
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (page.raster().activeCount() != 0 && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(10);
        }
        assertEquals(0, page.raster().activeCount(), "Фон должен закончить работу, а не остаться заменой");
    }

    private static void update(ComparisonGameFixture page, SessionPosition next, boolean vector) throws Exception {
        long bytes = page.raster().usedBytes();
        edt(() -> {
            page.present(next);
            return null;
        });
        if (vector) {
            assertEquals(bytes, page.raster().usedBytes());
            assertEquals(0, page.raster().activeCount());
        }
    }

    private static void cropSame(BufferedImage a, BufferedImage b, int x, int y, int w, int h) {
        assertArrayEquals(a.getRGB(x, y, w, h, null, 0, w), b.getRGB(x, y, w, h, null, 0, w));
    }

    @Test
    void observerCanSwitchAtMinimumScreenAndBothLabelsFit() throws Exception {
        var initial = new SessionPosition(ComparisonGameFixture.game(Optional.empty()));
        assertTrue(initial.screen().key().spectator());
        for (String language : Words.languages()) {
            var page = edt(() -> new ComparisonGameFixture(initial, language));
            try {
                var classic = edt(page::paint);
                captionsFit(classic, language);
                edt(() -> {
                    page.toggle();
                    return null;
                });
                eventually(() -> page.raster().activeCount() == 0);
                assertTrue(page.raster().usedBytes() > 0);
                assertNotEquals(classic.getRGB(890, 374), edt(page::paint).getRGB(890, 374));
                assertTrue(page.sent().isEmpty());
                edt(() -> {
                    page.toggle();
                    page.toggle();
                    page.toggle();
                    return null;
                });
                eventually(() -> page.raster().activeCount() == 0);
                assertEquals(0, page.raster().usedBytes());
                same(classic, edt(page::paint));
            } finally {
                page.close();
            }
        }
    }

    private static void captionsFit(BufferedImage image, String language) {
        var g = image.createGraphics();
        try {
            var words = new Words(language);
            for (String key : List.of("background.classic", "background.vector")) {
                String label = words.text(key);
                assertNotEquals(key, label);
                for (String family : List.of(Font.SANS_SERIF, Font.DIALOG, Font.SERIF,
                        Font.MONOSPACED, Font.DIALOG_INPUT)) {
                    var font = g.getFontMetrics(new Font(family, Font.BOLD, 14));
                    int width = font.stringWidth(label);
                    // Оставляем запас слева и справа, независимо от подстановки шрифта конкретной ОС.
                    assertTrue(width <= Camera.MINI - 16,
                            () -> language + ": " + family + " / " + label + " = " + width);
                }
            }
        } finally {
            g.dispose();
        }
    }

    private record Played(byte[] map, byte[] position,
                          GameSnapshot snapshot) {
    }
}
