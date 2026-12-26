package com.kniazkov.war.session;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.time.Clock;
import java.util.zip.CRC32C;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Формат P02 должен отвергать недопустимую историю даже с корректной контрольной суммой. */
final class HabitArchiveTest {
    @TempDir
    Path root;

    @Test
    void rejectsFutureObservationAndZeroCount() throws IOException {
        var archer = Orders.world().troops().add(Orders.TYPES.archer(), Side.RED, Orders.FIELD);
        var target = new Cell(11, 11);
        var enemy = archer.state().troops().add(Orders.TYPES.orc(), Side.BLUE, target);
        var game = Orders.apply(Orders.start(enemy.state()), Orders.to(target, archer.id()));
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(game);
            var bytes = files.readPosition(number, 100000);
            var data = ByteBuffer.wrap(bytes);
            // Последняя запись наблюдения содержит раунд и счётчик; затем пустой список
            // действующих учтённых походов, пустая история силы и контрольная сумма.
            int round = bytes.length - 5 * Integer.BYTES;
            assertEquals(1, data.getInt(round));
            assertEquals(1, data.getInt(round + Integer.BYTES));
            data.putInt(round, 2);
            files.update(number, checksum(bytes));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
            data.putInt(round, 1).putInt(round + Integer.BYTES, 0);
            files.update(number, checksum(bytes));
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
        }
    }

    private static byte[] checksum(byte[] bytes) {
        var crc = new CRC32C();
        int length = bytes.length - Integer.BYTES;
        crc.update(bytes, 0, length);
        ByteBuffer.wrap(bytes).putInt(length, (int) crc.getValue());
        return bytes;
    }
}
