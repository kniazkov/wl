package com.kniazkov.war.app;

import com.kniazkov.war.ui.menu.ProgressStatus;
import java.awt.EventQueue;
import java.util.function.Consumer;

/** Одна ожидающая доставка в EDT; промежуточные события заменяются последним состоянием. */
final class ProgressMailbox {
    private final Consumer<ProgressStatus> display;
    private ProgressStatus pending;
    private boolean queued;
    private boolean closed;

    ProgressMailbox(Consumer<ProgressStatus> display) {
        this.display = display;
    }

    synchronized void offer(ProgressStatus status) {
        if (!closed) {
            pending = status;
            if (!queued) {
                queued = true;
                EventQueue.invokeLater(this::deliver);
            }
        }
    }

    private void deliver() {
        ProgressStatus value;
        synchronized (this) {
            value = pending;
            pending = null;
            queued = false;
        }
        if (value != null) {
            display.accept(value);
        }
    }

    // Вызывается только в EDT, поэтому старая доставка не может обогнать смену страницы.
    synchronized void discard() {
        closed = true;
        pending = null;
    }
}
