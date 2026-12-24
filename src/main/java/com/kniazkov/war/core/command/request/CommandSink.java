package com.kniazkov.war.core.command.request;

import com.kniazkov.war.core.event.CommandResult;
import java.util.concurrent.CompletionStage;

/** Приёмник команд одной стороны. Сторону задаёт сеанс при подключении игрока. */
@FunctionalInterface
public interface CommandSink {
    /**
     * Ставит запрос в очередь без ожидания исполнения. Изменение позиции подтверждается
     * только после автосохранения. Обработку ответа в интерфейсе или ИИ следует передать
     * своему исполнителю через {@link CompletionStage#thenAcceptAsync(java.util.function.Consumer,
     * java.util.concurrent.Executor)}.
     * @param request команда с ключом позиции, в которой игрок принял решение
     * @return будущий результат команды, при остановке сеанса возможна ошибка исполнения
     */
    CompletionStage<CommandResult> submit(CommandRequest request);
}
