package com.kniazkov.war.session;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.archive.UnsupportedSaveException;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32C;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сбой в одной партии не разрешает откат и не мешает остальным. */
final class ArchiveFailureTest {
    @TempDir
    Path root;

    @Test
    void damagedAndMissingFilesRemainVisibleAlongsideAWorkingGame() throws IOException {
        var initial = SessionScenario.orders(Side.RED);
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", Clock.systemUTC());
            for (int i = 1; i <= 4; i++) {
                games.create(initial);
            }
            Path map = root.resolve("games/1.map");
            var bytes = Files.readAllBytes(map);
            bytes[100] ^= 1;
            Files.write(map, bytes);
            Files.write(root.resolve("games/2.wl"), new byte[]{1, 2, 3});
            Files.delete(root.resolve("games/3.map"));
            var list = games.list();
            assertEquals(List.of(4L, 3L, 2L, 1L), list.stream().map(SaveEntry::number).toList());
            for (var entry : list.subList(1, 4)) {
                assertEquals(SaveEntry.Status.DAMAGED, entry.status());
                assertTrue(entry.details().isEmpty());
                assertThrows(IOException.class, () -> games.open(entry.number(), SaveFailure::exit));
            }
            assertArrayEquals(bytes, Files.readAllBytes(map));
            try (var queue = games.open(4, SaveFailure::exit)) {
                assertEquals(initial.snapshot(), queue.current().game().snapshot());
            }
        }
    }

    @Test
    void unsupportedRulesAndFormatPreserveTheWriterVersionAndOriginalBytes() throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.5", Clock.systemUTC());
            var initial = Orders.start(Orders.world());
            games.create(initial);
            games.create(initial);
            byte[] later = changeVersion(root.resolve("games/1.wl"), 4);
            byte[] balance = changeVersion(root.resolve("games/2.map"), 8);
            for (var entry : games.list()) {
                assertEquals(SaveEntry.Status.UNSUPPORTED, entry.status());
                assertEquals("1.5", entry.application().orElseThrow());
                assertThrows(UnsupportedSaveException.class, () -> games.open(entry.number(), SaveFailure::exit));
            }
            assertArrayEquals(later, files.readPosition(1, 100000));
            assertArrayEquals(balance, files.readMap(2, 100000));
        }
    }

    @Test
    void refusesAValidMapFromAnotherProfileEvenWithTheSameGameNumber() throws IOException {
        try (var first = GameDirectory.open(root); var other = GameDirectory.open(root.resolve("other"))) {
            var games = new SavedGames(first, "1.0", Clock.systemUTC());
            var second = new SavedGames(other, "1.0", Clock.systemUTC());
            var map = Orders.map().terrain(new Cell(5, 6), Terrain.FOREST).build();
            long number = games.create(Orders.start(Orders.world()));
            assertEquals(number, second.create(Orders.start(new WorldState(map, Orders.castles()))));
            Files.write(root.resolve("games/1.map"), other.readMap(number, 100000));
            assertEquals(SaveEntry.Status.DAMAGED, games.list().getFirst().status());
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
        }
    }

    @Test
    void readsThePreviousPositionWithoutRewritingTheMapOrTheSave() throws IOException {
        var initial = Orders.start(Orders.world());
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(initial);
            var map = files.readMap(number, 100000);
            var data = files.readPosition(number, 100000);
            assertEquals(1, ByteBuffer.wrap(map).getInt(4));
            assertEquals(6, ByteBuffer.wrap(data).getInt(4));
            assertEquals(0, ByteBuffer.wrap(data).getInt(data.length - 8));
            // v5 без оценок, v4 без привычек; v3 и старше кодируют цвет без признака Optional.
            for (int version = 1; version <= 5; version++) {
                var old = previousFormat(data, version);
                files.update(number, checksum(old));
                try (var queue = games.open(number, SaveFailure::exit)) {
                    assertEquals(initial.snapshot(), queue.current().game().snapshot());
                    assertTrue(queue.current().forPlayer(Side.RED).observations().isEmpty());
                }
                assertArrayEquals(old, files.readPosition(number, 100000));
            }
            assertArrayEquals(map, files.readMap(number, 100000));
        }
    }

    @Test
    void rejectsAnObservationFromAFutureRoundEvenWithAnIntactChecksum() throws IOException {
        var first = Orders.world().troops().add(Orders.TYPES.archer(), Side.BLUE, Orders.ENEMY);
        var army = first.state().troops().add(Orders.TYPES.knight(), Side.RED, new Cell(24, 28));
        var game = Orders.start(army.state());
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(game);
            var data = files.readPosition(number, 100000);
            var record = ByteBuffer.wrap(data);
            assertEquals(1, record.getInt(data.length - 28));
            record.putInt(data.length - 28, 2);
            files.update(number, checksum(data));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
        }
    }

    @Test
    void reloadsRealMarchAndRejectsAnUnknownOrderOrAForgedDeadline() throws IOException {
        var army = Orders.world().troops().add(Orders.TYPES.catapult(), Side.RED, Orders.FIELD);
        var game = Orders.apply(Orders.start(army.state()), Orders.to(Orders.ENEMY, army.id()));
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(game);
            var data = files.readPosition(number, 100000);
            try (var queue = games.open(number, SaveFailure::exit)) {
                assertEquals(game.snapshot(), queue.current().game().snapshot());
                assertEquals(Strait.view(game).marches(), queue.current().forPlayer(Side.RED).marches());
            }
            // Последняя запись содержит номер, начало, срок, число переходов и две пары координат.
            // Один видимый поход красных даёт синим одну запись в новом хвосте формата 5.
            int order = data.length - 32 - 4 - 2 - Side.RED.name().length() - 4 - Long.BYTES
                    - 4 - 2 - Side.BLUE.name().length() - 4
                    - 2 - Side.RED.name().length() - 2 - "MARCH".length() - 2 - "TRAVEL".length() - 8;
            var record = ByteBuffer.wrap(data);
            assertEquals(1, record.getLong(order));
            assertEquals(6, record.getInt(order + 12));
            record.putLong(order, 2);
            files.update(number, checksum(data));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
            record.putLong(order, 1).putInt(order + 12, 0);
            files.update(number, checksum(data));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
            record.putInt(order + 12, 6).putShort(order + 22, (short) 0);
            files.update(number, checksum(data));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
        }
    }

    @Test
    void rejectsTrailingBytesAndInvalidLengthsEvenWithARecomputedChecksum() throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", Clock.systemUTC());
            long number = games.create(Orders.start(Orders.world()));
            var body = files.readPosition(number, 100000);
            byte[] longer = Arrays.copyOf(body, body.length + 1);
            files.update(number, checksum(longer));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
            ByteBuffer.wrap(body).putInt(body.length - 8, Integer.MAX_VALUE);
            files.update(number, checksum(body));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
        }
    }

    @Test
    void canDeleteBrokenAndUnsupportedGamesWithoutOpeningThem() throws IOException {
        var initial = Orders.start(Orders.world());
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            games.create(initial);
            games.create(initial);
            games.create(initial);
            games.create(initial);
            Files.delete(root.resolve("games/1.map"));
            Files.writeString(root.resolve("games/2.wl"), "Обрыв");
            changeVersion(root.resolve("games/3.wl"), 4);
            var list = games.list();
            assertEquals(SaveEntry.Status.UNSUPPORTED, list.get(1).status());
            for (var entry : list.subList(1, 4)) {
                games.delete(entry);
                assertTrue(Files.notExists(root.resolve("games/" + entry.number() + ".wl")));
                assertTrue(Files.notExists(root.resolve("games/" + entry.number() + ".map")));
            }
            assertEquals(List.of(list.getFirst()), games.list());
            try (var neighbor = games.open(4, SaveFailure::exit)) {
                assertEquals(initial.snapshot(), neighbor.current().game().snapshot());
            }
        }
    }

    private static byte[] previousFormat(byte[] data, int version) {
        var old = Arrays.copyOf(data, data.length - (version < 5 ? 3 : 1) * Integer.BYTES);
        if (version < 4) {
            int flag = 46 + Short.toUnsignedInt(ByteBuffer.wrap(old).getShort(20));
            assertEquals(1, old[flag]);
            System.arraycopy(old, flag + 1, old, flag, old.length - flag - 1);
            old = Arrays.copyOf(old, old.length - 1 - (3 - version) * Integer.BYTES);
        }
        ByteBuffer.wrap(old).putInt(4, version);
        return old;
    }

    private static byte[] changeVersion(Path path, int offset) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        ByteBuffer.wrap(bytes).putInt(offset, 99);
        Files.write(path, checksum(bytes));
        return bytes;
    }

    private static byte[] checksum(byte[] bytes) {
        var crc = new CRC32C();
        int length = bytes.length - Integer.BYTES;
        crc.update(bytes, 0, length);
        ByteBuffer.wrap(bytes).putInt(length, (int) crc.getValue());
        return bytes;
    }
}
