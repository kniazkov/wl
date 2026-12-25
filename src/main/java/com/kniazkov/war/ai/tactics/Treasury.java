package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.view.Inspection;
import java.util.List;

/** Выплаты при текущих заказах без новых завоеваний, потерь и добычи. */
final class Treasury {
    static final int HORIZON = 5;
    static final Treasury EMPTY = new Treasury();

    private final long[] gold = new long[HORIZON + 1];

    private Treasury() {
    }

    Treasury(Inspection view) {
        long balance = 0;
        for (var site : view.ownStackCells()) {
            for (var unit : view.ownStack(site).orElseThrow().units()) {
                balance -= unit.type().salary();
            }
        }
        var wages = new long[HORIZON + 1];
        for (var site : view.ownCastleCells()) {
            var town = view.ownCastle(site).orElseThrow();
            balance += town.tax();
            if (town.order().isPresent()) {
                var guards = view.ownStack(site).map(stack -> stack.units()).orElse(List.of());
                charge(wages, town.order().orElseThrow(), bonuses(guards));
            }
        }
        gold[0] = view.gold();
        for (int delay = 1; delay <= HORIZON; delay++) {
            balance -= wages[delay];
            gold[delay] = gold[delay - 1] + balance;
        }
    }

    static int bonuses(List<Unit> guards) {
        return Math.toIntExact(guards.stream().flatMap(unit -> unit.bonuses().stream())
                .filter(bonus -> bonus == Bonus.PRODUCTION).count());
    }

    private void charge(long[] wages, ProductionOrder initial, int bonuses) {
        var order = initial;
        for (int delay = 1; delay <= HORIZON; delay++) {
            if (!order.ready()) {
                order = order.advance(bonuses);
            }
            if (order.ready()) {
                wages[delay] += order.type().salary();
                order = new ProductionOrder(order.type());
            }
        }
    }

    int shortage() {
        for (int delay = 1; delay <= HORIZON; delay++) {
            if (gold[delay] < 0) {
                return delay;
            }
        }
        return Integer.MAX_VALUE;
    }

    /** На первую покупку требуются деньги сейчас. Вторую можно оплатить после сбора налогов. */
    boolean permits(int round, int now, int total) {
        long reserve = 0;
        if (round >= TurnState.FIRST_RECRUITMENT_ROUND - 1 && gold[1] >= KnightOffer.PRICE_STEP) {
            reserve = KnightOffer.PRICE_STEP;
        }
        return now <= gold[0] && total <= gold[1] - reserve && total <= gold[2];
    }
}
