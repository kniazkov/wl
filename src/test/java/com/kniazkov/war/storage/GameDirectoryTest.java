package com.kniazkov.war.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Файлы партии, сбои записи и взаимное исключение экземпляров приложения. */
final class GameDirectoryTest {
    @TempDir
    Path temporary;

    @Test
    void selectsTheProfileIndependentlyOfTheWorkingDirectory() throws IOException {
        var home = temporary.resolve("Имя игрока");
        var env = Map.of("LOCALAPPDATA", temporary.toString(), "XDG_DATA_HOME", home.toString());
        assertEquals(temporary.resolve("WL"), UserDirectory.resolve("Windows 11", env, ""));
        assertEquals(home.resolve("wl"), UserDirectory.resolve("Linux", env, ""));
        var fallback = home.resolve(".local/share/wl");
        assertEquals(fallback, UserDirectory.resolve("Linux", Map.of(), home.toString()));
        assertEquals(fallback, UserDirectory.resolve("Linux", Map.of("XDG_DATA_HOME", ""), home.toString()));
        assertThrows(IOException.class, () -> UserDirectory.resolve("Windows 11", Map.of(), home.toString()));
        assertThrows(IOException.class, () -> UserDirectory.resolve("Linux", Map.of(), "."));
        assertFalse(Files.exists(home));
    }

    @Test
    void locksTheProfileUntilCloseEvenAfterASecondOpenAttempt() throws IOException {
        Path profile = temporary.resolve("Мои игры");
        var first = GameDirectory.open(profile);
        try (first; var other = GameDirectory.open(temporary.resolve("Другой"))) {
            assertEquals(profile.toRealPath(), first.root());
            assertThrows(DirectoryBusyException.class, () -> GameDirectory.open(profile.resolve(".")));
            assertThrows(DirectoryBusyException.class, () -> GameDirectory.open(profile));
            first.write(2, new byte[]{1, 2});
            assertTrue(other.numbers().isEmpty());
        }
        try (var next = GameDirectory.open(profile)) {
            first.close();
            assertThrows(IOException.class, () -> first.write(2, new byte[]{3}));
            assertArrayEquals(new byte[]{1, 2}, next.read(2, 2));
            assertThrows(DirectoryBusyException.class, () -> GameDirectory.open(profile));
        }
    }

    @Test
    void releasesTheLockIfOpeningGamesFails() throws IOException {
        Path games = Files.createFile(temporary.resolve("games"));
        assertThrows(IOException.class, () -> GameDirectory.open(temporary));
        assertTrue(Files.isRegularFile(games));
        Files.delete(games);
        try (var data = GameDirectory.open(temporary)) {
            assertTrue(data.numbers().isEmpty());
        }
    }

    @Test
    void listsOnlyPublishedNamesAndReadsWithinTheSizeLimit() throws IOException {
        try (var data = GameDirectory.open(temporary)) {
            Path games = temporary.resolve("games");
            data.write(12, new byte[]{1, 2, 3});
            data.write(2, new byte[]{4});
            data.write(12, new byte[]{5, 6});
            Files.writeString(games.resolve(".wl-7.tmp"), "обрыв");
            Files.createFile(games.resolve("01.wl"));
            Files.createFile(games.resolve("9999999999999999999.wl"));
            assertEquals(List.of(2L, 12L), data.numbers());
            assertArrayEquals(new byte[]{4}, data.read(2, 1));
            assertArrayEquals(new byte[]{5, 6}, data.read(12, 2));
            assertThrows(IOException.class, () -> data.read(12, 1));
            assertThrows(IOException.class, () -> data.read(10, 2));
            assertThrows(IllegalArgumentException.class, () -> data.write(0, new byte[]{1}));
        }
    }

    @Test
    void neverPublishesPartialData() throws IOException {
        Path target = temporary.resolve("1.wl");
        AtomicFile.Content interrupted = output -> {
            output.write(123);
            throw new IOException("Запись прервана");
        };
        assertThrows(IOException.class, () -> AtomicFile.replace(target, interrupted));
        assertFalse(Files.exists(target));
        Files.writeString(target, "последняя запись");
        assertThrows(IOException.class, () -> AtomicFile.replace(target, interrupted));
        assertEquals("последняя запись", Files.readString(target));
        try (var entries = Files.list(temporary)) {
            assertEquals(List.of(target), entries.toList());
        }
        AtomicFile.replace(target, output -> {
            output.write(22);
            assertEquals("последняя запись", Files.readString(target));
        });
        assertArrayEquals(new byte[]{22}, Files.readAllBytes(target));
    }
}
