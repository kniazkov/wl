package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.defense.ThreatResult;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.move.PresumedMove;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Проверенный физический ответ и независимые смысловые признаки на конкретной ветви.
 * @param status результат переоценки
 * @param action каноническое действие для совместной проверки P14
 * @param reasons актуальные причины, не часть физического ключа
 * @param threats повторно проверенные сроки и неполные сведения P07
 * @param arrival момент состоявшегося условного прибытия
 * @param move проверенное расписание и ресурсы
 */
public record PeacefulEvaluation(Status status, ActionEvaluation action, Set<PeacefulReason> reasons,
                                 List<ThreatResult> threats, Optional<TurnMoment> arrival,
                                 Optional<PresumedMove> move) {
    /** Сохраняет полный результат и проверяет соответствие статуса маршруту. */
    public PeacefulEvaluation {
        reasons = Set.copyOf(reasons);
        threats = List.copyOf(threats);
        if ((status == Status.AVAILABLE) != move.isPresent() || move.isPresent() != arrival.isPresent()
                || move.isPresent() != (action instanceof ActionEvaluation.Available)) {
            throw new IllegalArgumentException("Несогласованный результат небоевого действия");
        }
    }

    /** Статусы независимой проверки; устаревший дескриптор не исполняется. */
    public enum Status {
        /** Путь подтверждён точным replay. */
        AVAILABLE,
        /** Состав больше не соответствует исходному месту или стороне. */
        STALE,
        /** Нарушено известное ограничение действия. */
        IMPOSSIBLE,
        /** Нельзя подтвердить точный путь при доступных сведениях. */
        UNKNOWN
    }
}
