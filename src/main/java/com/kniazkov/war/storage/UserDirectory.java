package com.kniazkov.war.storage;

import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Map;

/** Путь к данным пользователя, общий для всех установок игры. */
public final class UserDirectory {
    private UserDirectory() {
    }

    /**
     * Определяет каталог без обращения к диску и без привязки к расположению JAR.
     * @return абсолютный путь к данным игры
     * @throws IOException если у системы нет подходящего каталога
     */
    public static Path current() throws IOException {
        return resolve(System.getProperty("os.name"), System.getenv(), System.getProperty("user.home"));
    }

    static Path resolve(String system, Map<String, String> environment, String home) throws IOException {
        if (system.startsWith("Windows")) {
            return absolute(environment.get("LOCALAPPDATA"), "LOCALAPPDATA").resolve("WL");
        }
        if ("Linux".equals(system)) {
            String data = environment.get("XDG_DATA_HOME");
            if (data == null || data.isEmpty()) {
                return absolute(home, "user.home").resolve(".local/share/wl");
            }
            return absolute(data, "XDG_DATA_HOME").resolve("wl");
        }
        throw new IOException("Неизвестный каталог данных для системы " + system);
    }

    private static Path absolute(String value, String source) throws IOException {
        try {
            if (value != null && Path.of(value).isAbsolute()) {
                return Path.of(value);
            }
        } catch (InvalidPathException invalid) {
            throw new IOException("Неверный путь в " + source, invalid);
        }
        throw new IOException("Не задан абсолютный путь в " + source);
    }
}
