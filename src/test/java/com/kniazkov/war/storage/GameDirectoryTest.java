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
            first.create(2, new byte[]{8}, new byte[]{1, 2});
            assertTrue(other.numbers().isEmpty());
        }
        try (var next = GameDirectory.open(profile)) {
            first.close();
            assertThrows(IOException.class, () -> first.update(2, new byte[]{3}));
            assertArrayEquals(new byte[]{1, 2}, next.readPosition(2, 2));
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
            data.create(12, new byte[]{7}, new byte[]{1, 2, 3});
            data.create(2, new byte[]{8}, new byte[]{4});
            data.update(12, new byte[]{5, 6});
            Files.writeString(games.resolve(".wl-7.tmp"), "обрыв");
            Files.createFile(games.resolve("01.wl"));
            Files.createFile(games.resolve("9999999999999999999.wl"));
            assertEquals(List.of(2L, 12L), data.numbers());
            assertArrayEquals(new byte[]{4}, data.readPosition(2, 1));
            assertArrayEquals(new byte[]{5, 6}, data.readPosition(12, 2));
            assertThrows(IOException.class, () -> data.readPosition(12, 1));
            assertThrows(IOException.class, () -> data.readPosition(10, 2));
            assertThrows(IllegalArgumentException.class, () -> data.update(0, new byte[]{1}));
        }
    }

    @Test
    void publishesOnlyWithTheFirstPositionAndNeverReplacesTheMap() throws IOException {
        try (var data = GameDirectory.open(temporary)) {
            assertEquals(1, data.nextNumber());
            Path games = temporary.resolve("games");
            Files.writeString(games.resolve("1.map"), "сбой до первой позиции");
            assertEquals(2, data.nextNumber());
            assertTrue(data.numbers().isEmpty());
            assertThrows(IOException.class, () -> data.create(1, new byte[0], new byte[0]));
            assertThrows(IOException.class, () -> data.update(1, new byte[0]));
            data.create(2, new byte[]{1, 2}, new byte[]{3});
            var origin = games.resolve("2.map");
            var marked = Files.setLastModifiedTime(origin, java.nio.file.attribute.FileTime.fromMillis(2000));
            var stamp = Files.getLastModifiedTime(marked);
            data.update(2, new byte[]{4});
            assertThrows(IOException.class, () -> data.create(2, new byte[]{11}, new byte[]{22}));
            assertEquals(stamp, Files.getLastModifiedTime(origin));
            assertArrayEquals(new byte[]{1, 2}, data.readMap(2, 2));
            assertArrayEquals(new byte[]{4}, data.readPosition(2, 1));
            Files.delete(origin);
            assertEquals(List.of(2L), data.numbers());
            assertThrows(IOException.class, () -> data.update(2, new byte[0]));
            assertArrayEquals(new byte[]{4}, data.readPosition(2, 1));
        }
    }

    @Test
    void deletesOnlyPublishedRegularFilesOfOneGame() throws IOException {
        var folder = temporary.resolve("games");
        try (var data = GameDirectory.open(temporary)) {
            data.create(1, new byte[]{3}, new byte[]{4});
            data.create(11, new byte[]{5}, new byte[]{6});
            Files.writeString(folder.resolve("1.wl.bak"), "Копия");
            Files.writeString(folder.resolve("2.map"), "Отдельная карта");
            assertThrows(IllegalArgumentException.class, () -> data.delete(0));
            assertThrows(IOException.class, () -> data.delete(2));
            data.delete(1);
            assertTrue(Files.notExists(folder.resolve("1.map")));
            assertTrue(Files.notExists(folder.resolve("1.wl")));
            assertEquals("Копия", Files.readString(folder.resolve("1.wl.bak")));
            assertEquals("Отдельная карта", Files.readString(folder.resolve("2.map")));
            assertEquals(List.of(11L), data.numbers());
            assertArrayEquals(new byte[]{5}, data.readMap(11, 1));
            assertArrayEquals(new byte[]{6}, data.readPosition(11, 1));
        }
    }

    @Test
    void refusesDirectoriesBeforeRemovingEitherFile() throws IOException {
        var folder = temporary.resolve("games");
        try (var data = GameDirectory.open(temporary)) {
            var map = Files.createDirectory(folder.resolve("1.map"));
            var position = Files.writeString(folder.resolve("1.wl"), "Позиция");
            assertThrows(IOException.class, () -> data.delete(1));
            assertEquals("Позиция", Files.readString(position));
            assertTrue(Files.isDirectory(map));
            Files.createDirectory(folder.resolve("2.wl"));
            Files.writeString(folder.resolve("2.map"), "Карта");
            assertThrows(IOException.class, () -> data.delete(2));
            assertEquals("Карта", Files.readString(folder.resolve("2.map")));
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
