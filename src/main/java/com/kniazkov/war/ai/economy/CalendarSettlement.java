package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.SideEconomy;
import java.util.List;
import java.util.Map;

/** Завершает выплату, не меняя деньги между налогом и жалованием. */
final class CalendarSettlement {
    private CalendarSettlement() {
    }

    static CalendarPayment pay(CalendarWorld world, int round, List<FighterId> prescribed, List<String> assumptions) {
        var required = world.current();
        if (!required.shortfall(world.account.gold())) {
            if (!prescribed.isEmpty()) {
                throw new IllegalArgumentException("В этой выплате нет дезертиров");
            }
            world.account = world.account.paid(required);
            return new CalendarPayment(required, required.salaries(), 0, 0, List.of(), Map.of());
        }
        long missing = -required.balance() - world.account.gold();
        var stopped = world.stopAll();
        var losses = new CalendarDesertion(world, prescribed, assumptions, round).resolve(missing);
        var remaining = world.current();
        long forfeited = world.account.gold() + remaining.taxes() - remaining.salaries();
        world.account = SideEconomy.afterDesertion(remaining);
        return new CalendarPayment(required, remaining.salaries(), missing, forfeited, losses, stopped);
    }
}
