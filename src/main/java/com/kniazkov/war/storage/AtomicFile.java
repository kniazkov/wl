package com.kniazkov.war.storage;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Записывает новый файл рядом с прежним. Последняя операция публикует всю запись сразу. */
final class AtomicFile {
    private AtomicFile() {
    }

    static void replace(Path target, Content content) throws IOException {
        Path temporary = Files.createTempFile(target.getParent(), ".wl-", ".tmp");
        try {
            try (var channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                content.write(Channels.newOutputStream(channel));
                channel.force(true);
            }
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException failure) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    /** Записывает содержимое полностью, оставляя поток открытым. */
    @FunctionalInterface
    interface Content {
        void write(OutputStream destination) throws IOException;
    }
}
