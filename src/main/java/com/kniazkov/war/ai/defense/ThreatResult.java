package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.ferry.AssaultPlan;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import java.util.Optional;

/**
 * Срок отдельно проверенной угрозы P07. Подтверждение относится только к принятой модели.
 * @param candidate исходные ссылки и цель
 * @param status степень проверенности
 * @param start абсолютный момент начала отсчёта
 * @param movement допущение об очках движения
 * @param plan подтверждённое расписание с локальными номерами этой модели
 */
public record ThreatResult(ThreatCandidate candidate, Status status, TurnMoment start, Moment movement,
                           Optional<AssaultPlan> plan) {
    /** Проверяет согласованность расписания и степени знания. */
    public ThreatResult {
        if ((status == Status.POSSIBLE) != plan.isPresent()) {
            throw new IllegalArgumentException("Расписание должно быть подтверждено");
        }
    }

    /** {@return абсолютный момент первого удара в базовой модели} */
    public Optional<TurnMoment> deadline() {
        return plan.map(item -> new TurnMoment(Math.addExact(start.round(), item.round()), start.side()));
    }

    /** Результаты не смешивают отсутствие доказательства с невозможностью. */
    public enum Status {
        /** Общий P07 подтвердил путь в условной модели. */
        POSSIBLE,
        /** Известное структурное ограничение нарушено. */
        IMPOSSIBLE,
        /** P07 не подтвердил путь при доступных сведениях. */
        UNKNOWN,
        /** Маршрутная проверка не вошла в лимит. */
        OMITTED
    }
}
