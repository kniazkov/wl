package com.kniazkov.war.ui.input;

import com.kniazkov.war.core.event.RejectionReason;

/** Управление игровыми действиями человека на экране партии. */
public interface CommandControls {
    /**
     * Меняет только блокировку на время исполнения команды. Осмотр и камера остаются доступны.
     * После снятия блокировки действуют обычные ограничения хода, выбора и открытого окна.
     * @param blocked нужно ли временно игнорировать новые команды
     */
    void commandsBlocked(boolean blocked);

    /**
     * Показывает игроку причину отказа на языке интерфейса.
     * @param reason код отказа от сеанса
     */
    void showRejection(RejectionReason reason);
}
