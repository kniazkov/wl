package com.kniazkov.war.ai.economy;

import com.kniazkov.war.ai.pass.Pass;
import java.util.List;
import java.util.Map;

/** P11: отдельный календарь продолжающихся заказов и каждой явно заданной ветви. */
public enum CalendarPass implements Pass<CalendarQuery, CalendarReport> {
    /** Чистый прогноз без исполнения игровых приказов. */
    INSTANCE;

    @Override
    public CalendarReport analyze(CalendarQuery query) {
        var baseline = new CalendarBranch("Продолжение заказов", List.of(), Map.of());
        return new CalendarReport(new CalendarRun(query, baseline).run(), query.branches().stream()
                .map(branch -> new CalendarRun(query, branch).run()).toList());
    }
}
