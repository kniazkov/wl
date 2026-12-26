package com.kniazkov.war.ai.defense;

import java.util.Optional;

/**
 * Результат повторной проверки совместимости выбранных подкреплений.
 * @param status степень подтверждения
 * @param variant совместимый состав при успешной проверке
 */
public record PresumedDefenseSelection(Status status, Optional<DefenseVariant> variant) {
    /** Не допускает выдачу неподтверждённого состава. */
    public PresumedDefenseSelection {
        if ((status == Status.READY) != variant.isPresent()) {
            throw new IllegalArgumentException("Неподтверждённая оборона");
        }
    }

    /** Раздельные причины результата, без обещания исхода будущего боя. */
    public enum Status {
        /** Все выбранные пути совместимы до заданных сроков. */
        READY,
        /** Отчёт относится к иной условной ветви или параметрам. */
        STALE,
        /** Известно, что выбранный набор не может исполниться совместно. */
        IMPOSSIBLE,
        /** Независимый путь не был подтверждён. */
        UNKNOWN,
        /** Выбранный путь не вошёл в бюджет. */
        OMITTED
    }
}
