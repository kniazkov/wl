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
            assertEquals(2, ByteBuffer.wrap(data).getInt(4));
            assertEquals(0, ByteBuffer.wrap(data).getInt(data.length - 8));
            // В первом формате перед контрольной суммой ещё нет числа сторон с историей.
            var old = Arrays.copyOf(data, data.length - Integer.BYTES);
            ByteBuffer.wrap(old).putInt(4, 1);
            files.update(number, checksum(old));
            try (var queue = games.open(number, SaveFailure::exit)) {
                assertEquals(initial.snapshot(), queue.current().game().snapshot());
            }
            assertArrayEquals(old, files.readPosition(number, 100000));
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
            assertEquals(1, record.getInt(data.length - 12));
            record.putInt(data.length - 12, 2);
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
            ByteBuffer.wrap(body).putInt(body.length - 10, Integer.MAX_VALUE);
            files.update(number, checksum(body));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
        }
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
