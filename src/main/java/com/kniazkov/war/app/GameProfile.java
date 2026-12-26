package com.kniazkov.war.app;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.strength.SideStrengthPass;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.storage.GameDirectory;
import com.kniazkov.war.storage.UserDirectory;
import com.kniazkov.war.ui.desk.Preferences;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Optional;
import java.util.regex.Pattern;

/** Одна блокировка и один каталог продолжения на всё время работы приложения. */
public final class GameProfile implements AutoCloseable {
    private static final Pattern SETTINGS = Pattern.compile(
            "\\{\"language\":\"([a-zA-Z-]+)\",\"fullscreen\":(true|false),\"scale\":(0|[1-9][0-9]{2})\\}");
    private final GameDirectory directory;
    private final SavedGames games;

    private GameProfile(GameDirectory directory, StrengthAssessment assessment) {
        this.directory = directory;
        games = new SavedGames(directory, Main.version(), Clock.systemUTC(), assessment);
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
        return open(root, position -> Optional.of(SideStrengthPass.INSTANCE.analyze(new PositionGraph(position))));
    }

    static GameProfile open(Path root, StrengthAssessment assessment) throws IOException {
        return new GameProfile(GameDirectory.open(root), assessment);
    }

    /** {@return каталог данных для показа в настройках} */
    public Path root() {
        return directory.root();
    }

    /** {@return общий каталог партий с версией приложения из манифеста} */
    public SavedGames games() {
        return games;
    }

    Preferences settings() {
        try {
            var match = SETTINGS.matcher(new String(directory.settings(), StandardCharsets.UTF_8).strip());
            if (match.matches()) {
                return new Preferences(match.group(1), Boolean.parseBoolean(match.group(2)),
                        Integer.parseInt(match.group(3)));
            }
        } catch (IOException | IllegalArgumentException missing) {
            return Preferences.DEFAULT;
        }
        return Preferences.DEFAULT;
    }

    void store(Preferences settings) throws IOException {
        String json = "{\"language\":\"%s\",\"fullscreen\":%s,\"scale\":%d}%n"
                .formatted(settings.language(), settings.fullscreen(), settings.scale());
        directory.storeSettings(json.getBytes(StandardCharsets.UTF_8));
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
