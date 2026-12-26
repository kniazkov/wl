package com.kniazkov.war.session;

import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.view.AssessmentProgress;
import java.util.function.Consumer;

/** Временная синхронная подписка на одну операцию, не передаёт событий после возврата оценщика. */
final class AssessmentDelivery implements Consumer<AssessmentProgress>, AutoCloseable {
    private final Thread owner = Thread.currentThread();
    private Consumer<AssessmentProgress> listener;
    private boolean open = true;

    AssessmentDelivery(Consumer<AssessmentProgress> listener) {
        this.listener = listener;
    }

    @Override
    public void accept(AssessmentProgress progress) {
        // Другие потоки не владеют операцией. Оценщик сообщает о готовых работах в вызывающем потоке.
        if (Thread.currentThread() == owner && open) {
            Computation.checkpoint();
            listener.accept(progress);
        }
    }

    @Override
    public void close() {
        open = false;
        listener = AssessmentProgress.IGNORE;
    }
}
