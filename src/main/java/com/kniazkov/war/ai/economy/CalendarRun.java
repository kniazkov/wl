package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.turn.TurnPhase;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Исполняет только календарь одной выбранной ветви, а не партию или её генератор. */
final class CalendarRun {
    private final CalendarQuery query;
    private final CalendarBranch branch;
    private final CalendarTrace trace = new CalendarTrace();
    private final List<String> assumptions = new ArrayList<>();
    private final List<CalendarEvent> events;
    private CalendarWorld world;
    private Optional<PaymentDue> firstShortage = Optional.empty();
    private Optional<CalendarResult.Rejected> rejected = Optional.empty();

    CalendarRun(CalendarQuery query, CalendarBranch branch) {
        this.query = query;
        this.branch = branch;
        world = new CalendarWorld(query);
        events = events(query, branch);
        assumptions.add("Другие стороны не меняют расстановку и неизвестные заказы, кроме заданных событий");
        if (query.foreign().isPresent()) {
            assumptions.add("Чужая казна, блокировка и заказы заданы как допущения; скрытые бонусы не учитываются");
        }
        if (query.graph().turn().phase().isEmpty()) {
            assumptions.add("Скрытый служебный этап: считаем ближайшую выплату со следующего раунда");
        }
    }

    CalendarResult run() {
        int start = query.graph().round();
        var turn = query.graph().turn();
        boolean pending = CalendarChronology.pending(turn, query.side());
        trace.add(world, CalendarTrace.Point.simple(start, CalendarStep.Phase.INITIAL, pending));
        if (turn.phase().filter(TurnPhase::terminal).isPresent()) {
            return result();
        }
        for (int round = start; round <= query.throughRound() && world.continues() && rejected.isEmpty(); round++) {
            if (round > start) {
                release(round);
                pay(round);
            } else if (pending) {
                pay(round);
            }
            actions(round);
            if (round == query.throughRound()) {
                break;
            }
        }
        return result();
    }

    private void release(int round) {
        var releases = new CalendarProduction(world).advance(round);
        trace.add(world, new CalendarTrace.Point(round, CalendarStep.Phase.PRODUCTION, Optional.empty(),
                releases, Optional.empty(), CashFlow.NONE, true));
    }

    private void pay(int round) {
        var budget = world.current();
        long conditional = world.conditionalTax();
        var tax = new CashFlow(budget.taxes() - conditional, conditional, 0, 0);
        trace.add(world, new CalendarTrace.Point(round, CalendarStep.Phase.TAX, Optional.empty(), List.of(),
                Optional.empty(), tax, true));
        long missing = CalendarTrace.shortage(world, budget);
        if (missing > 0 && firstShortage.isEmpty()) {
            firstShortage = Optional.of(new PaymentDue(round, budget, missing));
        }
        var prescribed = branch.desertions().getOrDefault(round, List.of());
        var payment = CalendarSettlement.pay(world, round, prescribed, assumptions);
        trace.add(world, new CalendarTrace.Point(round, CalendarStep.Phase.PAYROLL, Optional.empty(), List.of(),
                Optional.of(payment), new CashFlow(0, 0, 0, payment.paid()), false));
    }

    private void actions(int round) {
        for (var event : events) {
            if (event.moment().round() == round && world.continues() && rejected.isEmpty()) {
                apply(event);
            }
        }
    }

    private void apply(CalendarEvent event) {
        var next = new CalendarWorld(world);
        try {
            var flow = CalendarActions.apply(next, event);
            trace.add(next, new CalendarTrace.Point(event.moment().round(), CalendarStep.Phase.ACTION,
                    Optional.of(event), List.of(), Optional.empty(), flow, false));
            world = next;
        } catch (IllegalArgumentException | IllegalStateException failure) {
            // Неудачная покупка или невозможное назначение не оставляют частично оплаченного события.
            rejected = Optional.of(new CalendarResult.Rejected(event, failure.getMessage()));
        }
    }

    private CalendarResult result() {
        return new CalendarResult(branch.name(), query.throughRound(), trace.steps(), firstShortage, rejected,
                assumptions);
    }

    private static List<CalendarEvent> events(CalendarQuery query, CalendarBranch branch) {
        var unique = new LinkedHashMap<String, CalendarEvent>();
        Stream.concat(query.mandatory().stream(), branch.events().stream()).forEach(event -> {
            if (!CalendarChronology.available(query.graph().turn(), event.moment())
                    || event.moment().round() > query.throughRound()) {
                throw new IllegalArgumentException("Событие вне горизонта или уже прошло: " + event.id());
            }
            var previous = unique.putIfAbsent(event.id(), event);
            if (previous != null && !previous.equals(event)) {
                throw new IllegalArgumentException("Противоречивый повтор события: " + event.id());
            }
        });
        return unique.values().stream().sorted(Comparator.comparing(CalendarEvent::moment)).toList();
    }
}
