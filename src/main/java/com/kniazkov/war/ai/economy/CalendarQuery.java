package com.kniazkov.war.ai.economy;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.side.Side;
import java.util.List;
import java.util.Optional;

/**
 * P11: календарь бюджета одной стороны по общей границе проверки.
 * @param graph исходный снимок
 * @param side оцениваемая сторона
 * @param throughRound последний проверяемый раунд включительно
 * @param mandatory обязательные разовые расходы всех вариантов
 * @param branches отдельные условные варианты
 * @param foreign допущения, обязательные только для чужой казны и заказов
 */
public record CalendarQuery(PositionGraph graph, Side side, int throughRound, List<CalendarEvent> mandatory,
                            List<CalendarBranch> branches, Optional<ForeignBudget> foreign) {
    /** Проверяет горизонт и границы знаний, фиксирует варианты. */
    public CalendarQuery {
        mandatory = List.copyOf(mandatory);
        branches = List.copyOf(branches);
        if (throughRound < graph.round() || foreign.isPresent() == (side == graph.facts().observer())
                || mandatory.stream().anyMatch(event -> !(event.action() instanceof CalendarAction.Expense))) {
            throw new IllegalArgumentException("Неверный горизонт, обязательные расходы или допущения");
        }
    }
}
