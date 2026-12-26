package com.kniazkov.war.app;

import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;
import java.util.concurrent.CompletableFuture;

/** Поверхность настоящего игрового окна для внеэкранного рисования. */
final class ProgressTestDisplay implements Display {
    private final GamePanel panel = new GamePanel();
    final CompletableFuture<Void> disposed = new CompletableFuture<>();

    @Override
    public GamePanel panel() {
        return panel;
    }

    @Override
    public int limit(boolean fullscreen) {
        return 100;
    }

    @Override
    public void configure(Preferences preferences) {
        panel.configure(preferences);
    }

    @Override
    public void dispose() {
        disposed.complete(null);
    }
}
