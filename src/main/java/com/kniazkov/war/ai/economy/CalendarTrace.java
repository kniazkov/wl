package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.production.PlannedRelease;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** Публикует неизменяемые фазы и составы, рабочая проекция остаётся внутри ветви. */
final class CalendarTrace {
    private final List<CalendarStep> steps = new ArrayList<>();

    void add(CalendarWorld world, Point point) {
        var army = world.forces.owned(world.side);
        var previous = steps.isEmpty() ? army : steps.getLast().army();
        var arrivals = difference(army, previous);
        var departed = difference(previous, army);
        long gold = point.phase() == CalendarStep.Phase.TAX
                ? Math.addExact(world.account.gold(), world.current().taxes()) : world.account.gold();
        steps.add(new CalendarStep(point.round(), point.phase(), point.event(), gold,
                world.account.productionBlocked(), world.current(), due(world, point), world.owned(), army,
                arrivals, departed, point.releases(), point.payment(), point.flow(), world.estimates()));
    }

    private static Optional<PaymentDue> due(CalendarWorld world, Point point) {
        if (!world.continues()) {
            return Optional.empty();
        }
        var budget = point.beforePayroll() ? world.current() : new CalendarProduction(world).preview();
        int round = point.round() + (point.beforePayroll() ? 0 : 1);
        return Optional.of(new PaymentDue(round, budget, shortage(world, budget)));
    }

    static long shortage(CalendarWorld world, Budget budget) {
        return budget.shortfall(world.account.gold()) ? -budget.balance() - world.account.gold() : 0;
    }

    private static List<CalendarFighter> difference(List<CalendarFighter> first, List<CalendarFighter> second) {
        var ids = second.stream().map(CalendarFighter::id).collect(Collectors.toSet());
        return first.stream().filter(unit -> !ids.contains(unit.id())).toList();
    }

    List<CalendarStep> steps() {
        return List.copyOf(steps);
    }

    record Point(int round, CalendarStep.Phase phase, Optional<CalendarEvent> event,
                 List<PlannedRelease> releases, Optional<CalendarPayment> payment, CashFlow flow,
                 boolean beforePayroll) {
        static Point simple(int round, CalendarStep.Phase phase, boolean beforePayroll) {
            return new Point(round, phase, Optional.empty(), List.of(), Optional.empty(), CashFlow.NONE,
                    beforePayroll);
        }
    }
}
