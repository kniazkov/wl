package com.kniazkov.war.ai.economy;

import java.util.List;
import java.util.Optional;

/**
 * Одна ветвь прогноза, в том числе неисполняемая из-за недостаточного финансирования.
 * @param name имя
 * @param throughRound граница проверки, а не гарантия бесконечного запаса
 * @param steps фазы по порядку
 * @param firstShortage первая нехватка средств на выплате
 * @param rejected действие, на котором ветвь перестала быть допустимой
 * @param assumptions явно неизвестные данные и условный выбор дезертиров
 */
public record CalendarResult(String name, int throughRound, List<CalendarStep> steps,
                             Optional<PaymentDue> firstShortage,
                             Optional<Rejected> rejected, List<String> assumptions) {
    /** Фиксирует историю без сохранения рабочей проекции. */
    public CalendarResult {
        steps = List.copyOf(steps);
        assumptions = List.copyOf(assumptions);
    }

    /**
     * Невозможное действие ветви без списания средств или изменения предшествующей позиции.
     * @param event событие
     * @param reason причина
     */
    public record Rejected(CalendarEvent event, String reason) {
    }
}
