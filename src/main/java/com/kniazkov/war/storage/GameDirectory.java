package com.kniazkov.war.storage;

import com.kniazkov.war.session.save.GameFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.regex.Pattern;

/** Один открытый каталог данных пользователя с отдельными файлами карты и позиции. */
public final class GameDirectory implements GameFiles, AutoCloseable {
    private static final String POSITION = ".wl";
    private static final String MAP = ".map";
    private static final Pattern NAME = Pattern.compile("([1-9][0-9]{0,18})(\\.wl|\\.map)");

    private final DirectoryLock lock;
    private final Path games;

    private GameDirectory(DirectoryLock lock, Path games) {
        this.lock = lock;
        this.games = games;
    }

    /**
     * Блокирует каталог пользователя на время работы приложения, затем открывает папку партий.
     * @param root каталог данных пользователя
     * @return хранилище, которое следует закрыть после завершения всех записей
     * @throws DirectoryBusyException если этот каталог уже занят
     * @throws IOException если каталог не удалось создать или открыть
     */
    public static GameDirectory open(Path root) throws IOException {
        var lock = DirectoryLock.acquire(root);
        try {
            return new GameDirectory(lock, Files.createDirectories(lock.root().resolve("games")));
        } catch (IOException | RuntimeException failure) {
            try {
                lock.close();
            } catch (IOException closing) {
                failure.addSuppressed(closing);
            }
            throw failure;
        }
    }

    /** {@return абсолютный путь к занятому каталогу пользователя} */
    public Path root() {
        return lock.root();
    }

    /**
     * Читает только файл настроек профиля.
     * @return содержимое настроек
     * @throws IOException если файл отсутствует, повреждён или каталог закрыт
     */
    public synchronized byte[] settings() throws IOException {
        lock.checkOpen();
        return read(root().resolve("settings.json"), 4096);
    }

    /**
     * Заменяет настройки независимо от карты и позиции любой партии.
     * @param data документ JSON в UTF-8
     * @throws IOException если запись не удалась
     */
    public synchronized void storeSettings(byte[] data) throws IOException {
        lock.checkOpen();
        AtomicFile.replace(root().resolve("settings.json"), output -> output.write(data));
    }

    @Override
    public synchronized List<Long> numbers() throws IOException {
        return numbers(false);
    }

    @Override
    public synchronized long nextNumber() throws IOException {
        List<Long> used = numbers(true);
        if (used.isEmpty()) {
            return 1;
        }
        if (used.getLast() < Long.MAX_VALUE) {
            return used.getLast() + 1;
        }
        long next = 1;
        for (long number : used) {
            if (number > next) {
                break;
            }
            next = number + 1;
        }
        return next;
    }

    private List<Long> numbers(boolean includeMaps) throws IOException {
        lock.checkOpen();
        try (var entries = Files.list(games)) {
            return entries.map(path -> path.getFileName().toString()).map(NAME::matcher)
                    .filter(match -> match.matches() && (includeMaps || POSITION.equals(match.group(2))))
                    .map(match -> match.group(1))
                    .filter(id -> id.length() < 19 || id.compareTo(Long.toString(Long.MAX_VALUE)) <= 0)
                    .map(Long::valueOf).sorted().toList();
        } catch (UncheckedIOException failure) {
            throw new IOException("Не удалось прочитать каталог " + games, failure);
        }
    }

    @Override
    public synchronized byte[] readMap(long number, int limit) throws IOException {
        return read(file(number, MAP), limit);
    }

    @Override
    public synchronized byte[] readPosition(long number, int limit) throws IOException {
        return read(file(number, POSITION), limit);
    }

    private static byte[] read(Path path, int limit) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Недоступен файл партии " + path);
        }
        try (var channel = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            long length = channel.size();
            if (length > limit) {
                throw new IOException("Слишком большая запись " + path);
            }
            var buffer = ByteBuffer.allocate((int) length);
            while (buffer.hasRemaining()) {
                if (channel.read(buffer) < 0) {
                    throw new IOException("Неполная запись " + path);
                }
            }
            return buffer.array();
        }
    }

    @Override
    public synchronized void create(long number, byte[] map, byte[] position) throws IOException {
        Path geography = file(number, MAP);
        Path state = file(number, POSITION);
        if (!Files.notExists(state, LinkOption.NOFOLLOW_LINKS)
                || !Files.notExists(geography, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException("Номер партии занят " + number);
        }
        AtomicFile.replace(geography, output -> output.write(map));
        try {
            AtomicFile.replace(state, output -> output.write(position));
        } catch (IOException | RuntimeException failure) {
            try {
                Files.deleteIfExists(geography);
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    @Override
    public synchronized void update(long number, byte[] position) throws IOException {
        Path state = file(number, POSITION);
        if (!Files.isRegularFile(state, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(file(number, MAP), LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Нет пары файлов партии " + number);
        }
        AtomicFile.replace(state, output -> output.write(position));
    }

    @Override
    public synchronized void delete(long number) throws IOException {
        var state = file(number, POSITION);
        var map = file(number, MAP);
        checkFile(state);
        if (!Files.notExists(map, LinkOption.NOFOLLOW_LINKS)) {
            checkFile(map);
            Files.delete(map);
        }
        // По позиции строится список. При незавершённом удалении запись останется видимой.
        Files.delete(state);
    }

    private static void checkFile(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !Files.isWritable(path)) {
            throw new IOException("Недоступен файл для удаления " + path);
        }
    }

    private Path file(long number, String suffix) throws IOException {
        lock.checkOpen();
        if (number < 1) {
            throw new IllegalArgumentException("Недопустимый номер партии " + number);
        }
        return games.resolve(number + suffix);
    }

    /** Снимает блокировку после окончания текущей операции с диском. */
    @Override
    public synchronized void close() throws IOException {
        lock.close();
    }
}
