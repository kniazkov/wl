package com.kniazkov.war.app;

import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.generation.balance.BalancePlan;
import com.kniazkov.war.generation.balance.BalanceResult;
import com.kniazkov.war.generation.terrain.TerrainPlan;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Words;
import com.kniazkov.war.ui.menu.Notice;
import com.kniazkov.war.ui.menu.ProgressStatus;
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
    private ProgressDisplay display;

    Creation(GamePanel panel, Page setup, Words words, Consumer<GameState> save) {
        this.panel = panel;
        this.setup = setup;
        this.words = words;
        this.save = save;
    }

    void start(NewGame game, Executor workers) {
        var work = new ProgressDisplay(panel, "create", ProgressStatus.unknown("progress.generationPrepare"),
                this::cancel);
        display = work;
        work.show();
        Thread.startVirtualThread(() -> {
            try {
                var random = ThreadLocalRandom.current();
                var plan = new BalancePlan(game, random.nextLong());
                work.offer(attempts(0));
                var result = plan.generate(workers, count -> work.offer(attempts(count)), () -> finished);
                if (result instanceof BalanceResult.Selected choice) {
                    work.offer(ProgressStatus.unknown("progress.generationFinish"));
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

    private static ProgressStatus attempts(int completed) {
        return ProgressStatus.counted("progress.generationAttempts", completed, TerrainPlan.LIMIT);
    }

    private void finish() {
        finished = true;
        if (display != null) {
            display.discard();
        }
    }

    void cancel() {
        if (!finished) {
            finish();
            panel.showPage(setup);
        }
    }

    void accept(GameState initial) {
        if (!finished) {
            finish();
            save.accept(initial);
        }
    }

    private void reject(String key, String detail) {
        if (!finished) {
            finish();
            panel.showPage(new Notice(key, detail, "back", () -> panel.showPage(setup), null));
        }
    }
}
