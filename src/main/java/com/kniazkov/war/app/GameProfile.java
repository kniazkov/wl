package com.kniazkov.war.app;

import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.storage.GameDirectory;
import com.kniazkov.war.storage.UserDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;

/** Одна блокировка и один каталог продолжения на всё время работы приложения. */
public final class GameProfile implements AutoCloseable {
    private final GameDirectory directory;
    private final SavedGames games;

    private GameProfile(GameDirectory directory) {
        this.directory = directory;
        games = new SavedGames(directory, Main.version(), Clock.systemUTC());
    }

    /**
     * Подключает постоянное хранилище текущего пользователя.
     * @return профиль для главного меню и всех сеансов
     * @throws IOException если данные недоступны или каталог уже занят
     */
    public static GameProfile open() throws IOException {
        return open(UserDirectory.current());
    }

    static GameProfile open(Path root) throws IOException {
        return new GameProfile(GameDirectory.open(root));
    }

    /** {@return каталог данных для показа в настройках} */
    public Path root() {
        return directory.root();
    }

    /** {@return общий каталог партий с версией приложения из манифеста} */
    public SavedGames games() {
        return games;
    }

    /**
     * Освобождает каталог при выходе из приложения после остановки сеансов.
     * @throws IOException если закрытие не удалось
     */
    @Override
    public void close() throws IOException {
        directory.close();
    }
}
