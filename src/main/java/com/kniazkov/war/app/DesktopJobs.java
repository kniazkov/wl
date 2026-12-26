package com.kniazkov.war.app;

import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.menu.Notice;
import java.awt.EventQueue;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Последовательные файловые операции и возврат результата в очередь окна. */
final class DesktopJobs {
    private final GamePanel panel;
    private final Executor files;
    private final BooleanSupplier closing;

    DesktopJobs(GamePanel panel, Executor files, BooleanSupplier closing) {
        this.panel = panel;
        this.files = files;
        this.closing = closing;
    }

    void waitFor(String title) {
        panel.showPage(new Notice(title, "", "", null, null));
    }

    <T> void run(String title, Operation<T> task, Consumer<T> done, Consumer<Exception> problem) {
        waitFor(title);
        execute(task, done, problem);
    }

    <T> void execute(Operation<T> task, Consumer<T> done, Consumer<Exception> problem) {
        files.execute(() -> {
            try {
                T value = task.perform();
                later(() -> done.accept(value));
            } catch (IOException | RuntimeException failure) {
                later(() -> problem.accept(failure));
            }
        });
    }

    private void later(Runnable action) {
        EventQueue.invokeLater(() -> {
            if (!closing.getAsBoolean()) {
                action.run();
            }
        });
    }

    @FunctionalInterface
    interface Operation<T> {
        T perform() throws IOException;
    }
}
