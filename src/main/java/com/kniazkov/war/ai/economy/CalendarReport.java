package com.kniazkov.war.ai.economy;

import java.util.List;

/**
 * Расчёт исходных заказов для P54 и независимых альтернатив P11.
 * @param baseline продолжение заказов без новой добычи и боевых потерь
 * @param branches конкретные варианты действий
 */
public record CalendarReport(CalendarResult baseline, List<CalendarResult> branches) {
    /** Фиксирует варианты. */
    public CalendarReport {
        branches = List.copyOf(branches);
    }
}
