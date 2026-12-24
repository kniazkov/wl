package com.kniazkov.war.storage;

import java.io.IOException;
import java.nio.file.Path;

/** Каталог данных уже занят другим экземпляром игры. */
public final class DirectoryBusyException extends IOException {
    private static final long serialVersionUID = 1L;

    DirectoryBusyException(Path root) {
        super("Игра уже запущена для каталога " + root);
    }
}
