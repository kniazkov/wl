package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.side.Side;
import java.util.List;
import java.util.Set;

/**
 * Конечный подготовленный набор P14 в позиции, где соперник получает ход.
 * @param actor отвечающая сторона
 * @param strength её исходная оценка S из P12
 * @param active стороны, действующие в исходной позиции
 * @param proposals готовые ответы, включая отказ для модели или расчёта из исходов
 * @param mode полный контрольный набор или ограниченная модель
 */
public record ResponseQuery(Side actor, double strength, Set<Side> active, List<ResponseProposal> proposals,
                            Mode mode) {
    /** Проверяет общий вход расчёта, фиксирует предложения и участников. */
    public ResponseQuery {
        active = Set.copyOf(active);
        proposals = List.copyOf(proposals);
        if (!active.contains(actor) || !Double.isFinite(strength) || strength < 0 || mode == null) {
            throw new IllegalArgumentException("Недопустимая позиция оценки ответов");
        }
        boolean needsBase = mode == Mode.MODEL || proposals.stream()
                .anyMatch(proposal -> proposal.evaluation() instanceof ResponseEvaluation.Outcomes);
        if (proposals.stream().allMatch(proposal -> proposal.evaluation() instanceof ResponseEvaluation.Impossible)
                || needsBase && proposals.stream()
                .noneMatch(proposal -> proposal.plan().equals(ResponsePlan.NONE))) {
            throw new IllegalArgumentException("Нет вариантов или обязательной базы без новой операции");
        }
    }

    /** Выбор режима из ТЗ. */
    public enum Mode {
        /** Явно заданные контрольные варианты: повторно не ограничивать. */
        COMPLETE,
        /** Не более трёх обычных вариантов вместе с отказом плюс обязательные цели. */
        MODEL
    }
}
