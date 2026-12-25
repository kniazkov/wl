package com.kniazkov.war.app;

import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Preferences;
import com.kniazkov.war.ui.desk.Words;
import com.kniazkov.war.ui.menu.Notice;
import com.kniazkov.war.ui.menu.OptionsPage;
import com.kniazkov.war.ui.menu.PausePage;
import com.kniazkov.war.ui.menu.SavesPage;
import com.kniazkov.war.ui.menu.SetupPage;
import com.kniazkov.war.ui.menu.TitlePage;
import java.awt.EventQueue;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Переходы между экранами выполняются в очереди окна. Работа с профилем строго последовательна. */
final class Desktop {
    private final Display window;
    private final GameProfile profile;
    private final GamePanel panel;
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private final ExecutorService workers = Executors.newFixedThreadPool(2, Thread.ofPlatform().daemon().factory());
    private Preferences options;
    private Creation creation;
    private SaveFailure blocked;
    private boolean closing;
    private Page setup;
    private SavesPage list;
    private Page map;

    Desktop(Display window, GameProfile profile) {
        this.window = window;
        this.profile = profile;
        options = profile.settings();
        panel = window.panel();
    }

    void start() {
        window.configure(options);
        menu();
    }

    private void menu() {
        map = null;
        list = null;
        setup = null;
        creation = null;
        run("loading", () -> profile.games().list(), this::title, problem ->
                error("access", problem, this::close, this::menu));
    }

    private void title(List<SaveEntry> entries) {
        panel.showPage(new TitlePage(Main.version(), !entries.isEmpty(), this::setup, () -> saves(entries),
                () -> settings(this::menu), this::close));
    }

    private void setup() {
        setup = new SetupPage(this::menu, this::generate);
        panel.showPage(setup);
    }

    private void generate(NewGame game) {
        creation = new Creation(panel, setup, new Words(options.language()), this::save);
        creation.start(game, workers);
    }

    private void save(GameState game) {
        run("saving", () -> profile.games().create(game), this::open,
                failure -> error("cannotSave", failure, () -> panel.showPage(setup), () -> save(game)));
    }

    private void saves(List<SaveEntry> entries) {
        list = new SavesPage(entries, this::menu, this::open);
        panel.showPage(list);
    }

    private void open(long number) {
        run("opening", () -> MapLoader.open(profile.games(), number, this::onFailure, this::pause), page -> {
            map = page;
            panel.showPage(page);
        }, failure -> {
            if (list == null) {
                error("readError", failure, this::menu, () -> open(number));
            } else {
                list.failed();
                panel.showPage(list);
            }
        });
    }

    private void onFailure(SaveFailure failure) {
        EventQueue.invokeLater(() -> {
            if (closing) {
                failure.exit();
            } else {
                blocked = failure;
                error("cannotSave", failure.cause(), this::close, () -> {
                    blocked = null;
                    waitFor("saving");
                    failure.retry();
                });
            }
        });
    }

    private void pause() {
        panel.showPage(new PausePage(map, () -> panel.showPage(map), () -> settings(this::pause),
                this::menu, this::close));
    }

    private void settings(Runnable back) {
        panel.showPage(new OptionsPage(options, profile.root().toString(), Main.version(), window::limit,
                back, choice -> apply(choice, back)));
    }

    private void apply(Preferences choice, Runnable back) {
        run("savingSettings", () -> {
            profile.store(choice);
            return choice;
        }, saved -> {
            options = saved;
            window.configure(saved);
            back.run();
        }, failure -> error("cannotApply", failure, back, () -> apply(choice, back)));
    }

    private void error(String title, Exception failure, Runnable leave, Runnable retry) {
        String reason = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        String button = blocked == null ? "back" : "quit";
        panel.showPage(new Notice(title, reason, button, leave, retry));
    }

    private void waitFor(String title) {
        panel.showPage(new Notice(title, "", "", null, null));
    }

    private <T> void run(String title, Operation<T> task, Consumer<T> done, Consumer<Exception> problem) {
        waitFor(title);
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
            if (!closing) {
                action.run();
            }
        });
    }

    void close() {
        if (closing) {
            return;
        }
        closing = true;
        if (creation != null) {
            creation.cancel();
        }
        if (blocked != null) {
            blocked.exit();
        }
        waitFor("closing");
        workers.shutdownNow();
        files.execute(() -> {
            try {
                profile.close();
            } catch (IOException failure) {
                System.err.println(failure.getMessage());
            } finally {
                EventQueue.invokeLater(window::dispose);
            }
        });
        files.shutdown();
    }

    @FunctionalInterface
    private interface Operation<T> {
        T perform() throws IOException;
    }
}
