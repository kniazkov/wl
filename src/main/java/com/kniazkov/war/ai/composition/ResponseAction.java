package com.kniazkov.war.ai.composition;

/** Переисполняемый дескриптор условного действия, не закэшированная оценка на старой расстановке. */
public interface ResponseAction {
    /**
     * Повторно проверяет доступность и считает непосредственные исходы только на данной ветви.
     * @param context общая позиция и накопленные ресурсы
     * @return результат, не меняющий исходный контекст
     */
    ActionEvaluation evaluate(ActionContext context);
}
