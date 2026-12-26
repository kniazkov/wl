package com.kniazkov.war.core.turn;

import java.util.concurrent.CancellationException;

/** Кооперативная остановка вычисления без изменения подтверждённой позиции. */
public final class Computation {
    private Computation() {
    }

    /**
     * Проверяет прерывание в потоке вычисления, не сбрасывая его.
     * @throws CancellationException если запрошено прекращение расчёта
     */
    public static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Расчёт отменён");
        }
    }
}
