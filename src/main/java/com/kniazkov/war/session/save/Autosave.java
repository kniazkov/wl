package com.kniazkov.war.session.save;

import com.kniazkov.war.engine.turn.GameSnapshot;
import java.io.IOException;

/** Запись подготовленного состояния партии перед публикацией. */
@FunctionalInterface
public interface Autosave {
    /**
     * Возвращает управление после полной записи. При сбое прежнее сохранение остаётся доступным.
     * @param snapshot снимок перехода, при повторе передаётся тот же экземпляр
     * @throws IOException если запись не удалась
     */
    void save(GameSnapshot snapshot) throws IOException;
}
