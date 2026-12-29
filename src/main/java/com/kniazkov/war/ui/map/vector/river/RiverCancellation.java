package com.kniazkov.war.ui.map.vector.river;

import java.util.concurrent.CancellationException;

/** Кооперативная остановка при подготовке новой сцены. */
final class RiverCancellation {
    private RiverCancellation() {
    }

    static void check() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Подготовка русла отменена");
        }
    }
}
