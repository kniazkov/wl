package com.kniazkov.war.ai.defense;

import java.util.List;
import java.util.Optional;

/**
 * Возможный ответ на конкретный штурм.
 * @param reserve выбранная группа
 * @param deadline цель и момент атаки
 * @param route индекс проверенного пути, -1 если пути нет
 * @param arrival срок фактического прибытия по этому пути
 * @param incoming конкретные прибывшие по пути воины, в том числе сопровождающие
 * @param status результат независимой проверки
 */
public record Reinforcement(Reserve reserve, AttackDeadline deadline, int route, Optional<TurnMoment> arrival,
                            List<Defender> incoming, Status status) {
    /** Фиксирует состав кандидата. */
    public Reinforcement {
        incoming = List.copyOf(incoming);
    }

    /** Причина допуска или отклонения группы. */
    public enum Status {
        /** Группа может прибыть в гарнизон до удара. */
        READY,
        /** Известен путь, но срок его завершения не подходит. */
        LATE,
        /** Даже выбранный состав не помещается в текущем гарнизоне. */
        NO_SPACE,
        /** Не найден законный путь с требуемым составом. */
        UNREACHABLE,
        /** Известное ограничение состава или цели нарушено. */
        IMPOSSIBLE,
        /** Маршрут не подтверждён в предполагаемой позиции. */
        UNKNOWN,
        /** Маршрут не проверен из-за лимита. */
        OMITTED
    }
}
