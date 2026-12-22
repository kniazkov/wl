package com.kniazkov.war.ai.pass;

import com.kniazkov.war.core.view.PositionKey;
import java.util.Objects;

/**
 * Сохраняет связь входных данных с позицией, для которой заказан расчёт.
 * Отправитель завершает построение снимка до передачи запроса рабочему потоку.
 *
 * @param <I> тип неизменяемого снимка
 * @param position позиция в момент постановки задачи
 * @param input входные данные без ссылок на изменяемое состояние партии
 */
public record PassRequest<I>(PositionKey position, I input) {
    /**
     * Проверяет наличие данных перед публикацией запроса.
     *
     * @throws NullPointerException если отсутствует ключ или снимок
     */
    public PassRequest {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(input, "input");
    }

    /**
     * Выполняет проход в вызывающем потоке и связывает ответ с исходным ключом.
     * Ошибка прохода передаётся вызывающему коду.
     *
     * @param <R> тип результата
     * @param pass выполняемый проход
     * @return ответ для исходной позиции
     */
    public <R> PassResult<R> run(Pass<I, R> pass) {
        return new PassResult<>(position, pass.analyze(input));
    }
}
