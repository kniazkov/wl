package com.kniazkov.war.ai.composition;

import java.util.List;

/**
 * Проверка одного порядка независимых действий на общей ветви.
 * @param initial условная исходная позиция и ресурсы
 * @param actions переисполняемые действия, а не готовые оценки из исходной позиции
 */
public record CompositionQuery(ActionContext initial, List<ResponseAction> actions) {
    /** Фиксирует конечный список действий. */
    public CompositionQuery {
        actions = List.copyOf(actions);
        if (actions.size() < 2) {
            throw new IllegalArgumentException("Совмещение требует нескольких действий");
        }
    }
}
