package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.PlannedRelease;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Неизменяемая точка календаря после одной фазы.
 * @param round раунд
 * @param phase стадия расчёта
 * @param event выполненное событие, если это действие
 * @param gold остаток; на стадии налогов показан промежуточный остаток до удержания
 * @param productionBlocked блокировка только последнего завершённого действия
 * @param budget доходы и жалование текущей армии
 * @param nextPayroll ближайшая выплата при неизменной обстановке
 * @param towns текущие владения и заказы
 * @param army размещённая армия
 * @param arrivals фактические пополнения в этой фазе
 * @param departed потери и увольнения в этой фазе
 * @param releases результаты выпуска, включая срывы
 * @param payment сведения о завершённом расчёте жалования
 * @param flow разовые и регулярные денежные потоки
 * @param estimatedTaxes замки, налог которых не раскрыт наблюдателю
 */
public record CalendarStep(int round, Phase phase, Optional<CalendarEvent> event, long gold,
                           boolean productionBlocked, Budget budget, Optional<PaymentDue> nextPayroll,
                           List<CalendarTown> towns, List<CalendarFighter> army, List<CalendarFighter> arrivals,
                           List<CalendarFighter> departed, List<PlannedRelease> releases,
                           Optional<CalendarPayment> payment, CashFlow flow, Set<Cell> estimatedTaxes) {
    /** Фиксирует все коллекции фазы. */
    public CalendarStep {
        towns = List.copyOf(towns);
        army = List.copyOf(army);
        arrivals = List.copyOf(arrivals);
        departed = List.copyOf(departed);
        releases = List.copyOf(releases);
        estimatedTaxes = Set.copyOf(estimatedTaxes);
    }

    /** Стадии календаря, независимо от показа служебных окон. */
    public enum Phase {
        /** Исходный снимок. */
        INITIAL,
        /** Учтён переход заказов, размещены успешные выпуски. */
        PRODUCTION,
        /** Учтены налоги до удержания жалования; блокировка ещё не меняется. */
        TAX,
        /** Завершена выплата и все потери. */
        PAYROLL,
        /** Завершено конкретное действие. */
        ACTION
    }
}
