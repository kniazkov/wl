package com.kniazkov.war.app;

import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Preferences;
import com.kniazkov.war.ui.desk.Words;
import com.kniazkov.war.ui.menu.DeletePage;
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
    private final MapLoader loader = new MapLoader();
    private Match match;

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
        closeMatch();
        files.execute(loader::close);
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
        list = new SavesPage(entries, this::menu, this::open, this::confirmDelete);
        panel.showPage(list);
    }

    private void confirmDelete(SaveEntry entry) {
        panel.showPage(new DeletePage(list, entry, () -> panel.showPage(list), () -> delete(entry)));
    }

    private void delete(SaveEntry entry) {
        run("deleting", () -> {
            profile.games().delete(entry);
            return entry;
        }, removed -> reload(), failure -> {
            String message = new Words(options.language()).text("deleteError", entry.number());
            panel.showPage(new Notice("cannotDelete", message, "back", this::reload, null));
        });
    }

    private void reload() {
        run("loading", () -> profile.games().list(), entries -> {
            if (entries.isEmpty()) {
                list = null;
                title(entries);
            } else {
                list.refresh(entries);
                panel.showPage(list);
            }
        }, failure -> error("access", failure, this::menu, this::reload));
    }

    void open(long number) {
        run("opening", () -> loader.open(profile.games(), number, this::onFailure), queue -> {
            try {
                match = new Match(number, queue, panel, this::pause, this::menu,
                        problem -> error("readError", problem, this::menu, () -> open(number)));
                match.resume();
            } catch (RuntimeException problem) {
                closeMatch();
                files.execute(loader::close);
                openFailed(number, problem);
            }
        }, failure -> openFailed(number, failure));
    }

    private void openFailed(long number, Exception failure) {
        if (list == null) {
            error("readError", failure, this::menu, () -> open(number));
        } else {
            list.failed();
            panel.showPage(list);
        }
    }

    private void onFailure(SaveFailure failure) {
        EventQueue.invokeLater(() -> {
            if (closing) {
                failure.exit();
            } else {
                blocked = failure;
                error("cannotSave", failure.cause(), this::close, () -> {
                    blocked = null;
                    if (match == null) {
                        waitFor("saving");
                    } else {
                        panel.showPage(match.page());
                    }
                    failure.retry();
                });
            }
        });
    }

    private void pause() {
        panel.showPage(new PausePage(match.page(), match::resume, () -> settings(this::pause),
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
        if (match == null) {
            loader.cancelOpening();
            release();
        } else {
            match.suspend(this::release);
        }
    }

    private void closeMatch() {
        if (match != null) {
            match.close();
            match = null;
        }
    }

    private void release() {
        closeMatch();
        files.execute(() -> {
            try {
                loader.close();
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
