package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.TurnView;
import java.util.Set;

/** Граница уже совершившихся действий на исходном снимке. */
final class CalendarChronology {
    private static final Set<TurnPhase> ORDERS = Set.of(TurnPhase.ORDERS, TurnPhase.PICKUP,
            TurnPhase.RUINS_REWARD, TurnPhase.CASTLE_PRODUCTION, TurnPhase.OBSERVATION_DECISION);
    private static final Set<TurnPhase> RECRUITMENT = Set.of(TurnPhase.RECRUITMENT,
            TurnPhase.RECRUITMENT_DECISION, TurnPhase.RECRUITMENT_ARRIVALS);
    private CalendarChronology() {
    }

    static boolean pending(TurnView turn, Side side) {
        return turn.phase().map(phase -> phase == TurnPhase.PRODUCTION_NOTICE
                || phase == TurnPhase.PAYROLL && turn.side().orElseThrow().compareTo(side) <= 0).orElse(false);
    }

    static boolean available(TurnView turn, CalendarMoment moment) {
        if (moment.round() != turn.round()) {
            return moment.round() > turn.round();
        }
        var phase = turn.phase();
        if (phase.isEmpty() || ORDERS.contains(phase.orElseThrow())) {
            return laterOrders(turn, moment);
        }
        var known = phase.orElseThrow();
        if (known == TurnPhase.PRODUCTION || known.terminal()) {
            return false;
        }
        return !RECRUITMENT.contains(known) || recruitment(turn, moment);
    }

    private static boolean laterOrders(TurnView turn, CalendarMoment moment) {
        return moment.phase() == CalendarMoment.Phase.ORDERS
                && turn.side().orElseThrow().compareTo(moment.actor()) <= 0;
    }

    private static boolean recruitment(TurnView turn, CalendarMoment moment) {
        if (moment.phase() == CalendarMoment.Phase.ORDERS) {
            return true;
        }
        int order = turn.side().orElseThrow().compareTo(moment.actor());
        return order < 0 || order == 0 && turn.phase().orElseThrow() != TurnPhase.RECRUITMENT_ARRIVALS;
    }
}
