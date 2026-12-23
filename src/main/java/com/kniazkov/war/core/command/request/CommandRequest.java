package com.kniazkov.war.core.command.request;

import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.view.PositionKey;
import java.util.Objects;

/**
 * Связывает команду человека или ИИ с позицией, для которой она подготовлена.
 * Сеанс сверяет ключ с текущей позицией перед передачей команды на исполнение.
 *
 * @param position ключ с идентификатором сеанса, версией позиции и стороной игрока
 * @param command действие и его параметры
 */
public record CommandRequest(PositionKey position, Command command) {
    /**
     * Проверяет наличие обеих частей запроса.
     *
     * @throws NullPointerException если отсутствует ключ позиции или команда
     */
    public CommandRequest {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(command, "command");
    }
}
