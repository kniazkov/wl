package com.kniazkov.war.session.queue;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

/** Сбой одной попытки записи. Первый ответ возобновляет работу потока сеанса. */
public final class SaveFailure {
    private final IOException cause;
    private final CompletableFuture<Boolean> decision = new CompletableFuture<>();

    SaveFailure(IOException cause) {
        this.cause = cause;
    }

    /** {@return причина сбоя записи} */
    public IOException cause() {
        return cause;
    }

    /** {@return принято ли решение повторить запись того же снимка} */
    public boolean retry() {
        return decision.complete(true);
    }

    /** {@return принято ли решение выйти с последним успешным сохранением} */
    public boolean exit() {
        return decision.complete(false);
    }

    boolean awaitRetry() {
        return decision.join();
    }
}
