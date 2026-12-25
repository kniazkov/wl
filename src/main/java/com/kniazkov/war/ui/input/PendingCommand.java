package com.kniazkov.war.ui.input;

import com.kniazkov.war.core.view.PositionKey;

/** Сопоставляет ответ об изменении партии с показом новой позиции в любом порядке. */
final class PendingCommand {
    private final PositionKey origin;
    private boolean applied;
    private boolean updated;

    PendingCommand(PositionKey origin) {
        this.origin = origin;
    }

    /** {@return можно ли снять блокировку после получения ответа об изменении партии} */
    boolean markApplied() {
        applied = true;
        return updated;
    }

    /**
     * {@return можно ли снять блокировку после обновления экрана}
     * @param shown ключ показанной позиции
     */
    boolean markDisplayed(PositionKey shown) {
        boolean same = origin.spectator() == shown.spectator()
                && (origin.spectator() || origin.observer() == shown.observer());
        if (same && origin.session().equals(shown.session()) && shown.revision() > origin.revision()) {
            updated = true;
        }
        return applied && updated;
    }
}
