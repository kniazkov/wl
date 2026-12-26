package com.kniazkov.war.session.queue;

import java.util.concurrent.CancellationException;
import java.util.function.Supplier;

/** Прерывание разрешено только до передачи подготовленного снимка на запись. */
final class Preparation {
    private Thread active;
    private boolean cancelled;

    <T> T run(Supplier<T> operation) {
        synchronized (this) {
            if (cancelled) {
                throw new CancellationException("Подготовка отменена");
            }
            active = Thread.currentThread();
        }
        try {
            return operation.get();
        } finally {
            synchronized (this) {
                active = null;
                // Не передаём сигнал вычисления файловой операции даже в случае гонки.
                Thread.interrupted();
            }
        }
    }

    // Линейная граница: отмена до неё запрещает запись; после неё запись не прерывается.
    synchronized void commit() {
        if (cancelled) {
            throw new CancellationException("Подготовка отменена");
        }
    }

    synchronized void cancel() {
        cancelled = true;
        if (active != null) {
            active.interrupt();
        }
    }
}
