package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.view.AssessmentProgress;
import java.util.function.Consumer;

/** Счёт полной модели и готовых строк. Между моделями внутренний счёт начинается снова. */
final class TimingProgress {
    private final int total;
    private final Consumer<AssessmentProgress> listener;
    private int models;
    private int rows;
    private int ready;

    TimingProgress(int total, Consumer<AssessmentProgress> listener) {
        this.total = total;
        this.listener = listener;
        publish(0);
    }

    void begin(int count) {
        rows = count;
        ready = 0;
        publish(0);
    }

    void completed(int count) {
        if (count < ready) {
            throw new IllegalStateException("Счёт готовых строк уменьшился");
        }
        ready = count;
        publish(count);
    }

    void finish() {
        if (ready != rows) {
            throw new IllegalStateException("Модель завершена не со всеми строками");
        }
        models++;
        rows = 0;
        publish(0);
    }

    private void publish(int count) {
        Computation.checkpoint();
        listener.accept(new AssessmentProgress(models, total, count, rows));
    }
}
