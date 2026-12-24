package com.kniazkov.war.storage;

import com.kniazkov.war.session.save.GameFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.regex.Pattern;

/** Один открытый каталог данных пользователя с отдельным файлом на партию. */
public final class GameDirectory implements GameFiles, AutoCloseable {
    private static final Pattern NAME = Pattern.compile("([1-9][0-9]{0,18})\\.wl");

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

    @Override
    public synchronized List<Long> numbers() throws IOException {
        lock.checkOpen();
        try (var entries = Files.list(games)) {
            return entries.map(path -> path.getFileName().toString()).map(NAME::matcher)
                    .filter(match -> match.matches()).map(match -> match.group(1))
                    .filter(id -> id.length() < 19 || id.compareTo(Long.toString(Long.MAX_VALUE)) <= 0)
                    .map(Long::valueOf).sorted().toList();
        } catch (UncheckedIOException failure) {
            throw new IOException("Не удалось прочитать каталог " + games, failure);
        }
    }

    @Override
    public synchronized byte[] read(long number, int limit) throws IOException {
        Path path = file(number);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Недоступен файл партии " + path);
        }
        try (var channel = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            long length = channel.size();
            if (length > limit) {
                throw new IOException("Слишком большая запись " + number);
            }
            var buffer = ByteBuffer.allocate((int) length);
            while (buffer.hasRemaining()) {
                if (channel.read(buffer) < 0) {
                    throw new IOException("Неполная запись " + number);
                }
            }
            return buffer.array();
        }
    }

    @Override
    public synchronized void write(long number, byte[] data) throws IOException {
        AtomicFile.replace(file(number), output -> output.write(data));
    }

    private Path file(long number) throws IOException {
        lock.checkOpen();
        if (number < 1) {
            throw new IllegalArgumentException("Недопустимый номер партии " + number);
        }
        return games.resolve(number + ".wl");
    }

    /** Снимает блокировку после окончания текущей операции с диском. */
    @Override
    public synchronized void close() throws IOException {
        lock.close();
    }
}
