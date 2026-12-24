package com.kniazkov.war.storage;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;

/** Исключительное владение данными. Файл остаётся на месте, блокировку снимает ОС. */
final class DirectoryLock implements AutoCloseable {
    // На Linux закрытие второго дескриптора того же файла может снять блокировку первого.
    private static final Set<Path> HELD = new HashSet<>();

    private final Path root;
    private final FileChannel channel;

    private DirectoryLock(Path root, FileChannel channel) {
        this.root = root;
        this.channel = channel;
    }

    static synchronized DirectoryLock acquire(Path directory) throws IOException {
        Path root = Files.createDirectories(directory).toRealPath();
        if (HELD.contains(root)) {
            throw new DirectoryBusyException(root);
        }
        FileChannel channel = FileChannel.open(root.resolve(".lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        try {
            if (channel.tryLock() == null) {
                throw new DirectoryBusyException(root);
            }
            HELD.add(root);
            return new DirectoryLock(root, channel);
        } catch (IOException | RuntimeException failure) {
            try {
                channel.close();
            } catch (IOException closing) {
                failure.addSuppressed(closing);
            }
            throw failure;
        }
    }

    Path root() {
        return root;
    }

    void checkOpen() throws IOException {
        if (!channel.isOpen()) {
            throw new IOException("Каталог уже закрыт " + root);
        }
    }

    @Override
    public void close() throws IOException {
        synchronized (DirectoryLock.class) {
            if (channel.isOpen()) {
                try {
                    channel.close();
                } finally {
                    HELD.remove(root);
                }
            }
        }
    }
}
