package com.kniazkov.war.app;

import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.generation.balance.BalancePlan;
import com.kniazkov.war.generation.balance.BalanceResult;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Words;
import com.kniazkov.war.ui.menu.Notice;
import java.awt.EventQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Одна генерация. Право на отмену или передачу записи получает первое событие в очереди окна. */
final class Creation {
    private final GamePanel panel;
    private final Page setup;
    private final Words words;
    private final Consumer<GameState> save;
    private volatile boolean finished;

    Creation(GamePanel panel, Page setup, Words words, Consumer<GameState> save) {
        this.panel = panel;
        this.setup = setup;
        this.words = words;
        this.save = save;
    }

    void start(NewGame game, Executor workers) {
        var notice = new Notice(game.map().size().length(), this::cancel);
        panel.showPage(notice);
        Thread.startVirtualThread(() -> {
            try {
                var random = ThreadLocalRandom.current();
                var plan = new BalancePlan(game, random.nextLong());
                var result = plan.generate(workers, count -> progress(notice, count), () -> finished);
                if (result instanceof BalanceResult.Selected choice) {
                    var initial = GeneratedGame.start(choice, random.nextLong());
                    EventQueue.invokeLater(() -> accept(initial));
                } else if (result instanceof BalanceResult.Failed failure) {
                    String reason = words.text("reason." + failure.reason());
                    String detail = words.text("reason", reason, failure.frequency());
                    EventQueue.invokeLater(() -> reject("noMap", detail));
                }
            } catch (RuntimeException problem) {
                if (!finished) {
                    EventQueue.invokeLater(() -> reject("unexpected", problem.getClass().getSimpleName()));
                }
            }
        });
    }

    private void progress(Notice notice, int count) {
        EventQueue.invokeLater(() -> {
            if (!finished) {
                notice.progress(count);
                panel.repaint();
            }
        });
    }

    void cancel() {
        if (!finished) {
            finished = true;
            panel.showPage(setup);
        }
    }

    void accept(GameState initial) {
        if (!finished) {
            finished = true;
            save.accept(initial);
        }
    }

    private void reject(String key, String detail) {
        if (!finished) {
            finished = true;
            panel.showPage(new Notice(key, detail, "back", () -> panel.showPage(setup), null));
        }
    }
}
