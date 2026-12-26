package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.PayrollLoss;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.rules.economy.DesertionOrder;
import java.util.ArrayList;
import java.util.List;

/** Условная ветвь дезертирства по тем же правилам типов и опоры, без розыгрыша партийного RNG. */
final class CalendarDesertion {
    private final CalendarWorld world;
    private final List<FighterId> prescribed;
    private final List<CalendarLoss> losses = new ArrayList<>();
    private final List<String> assumptions;
    private final int round;
    private int cursor;

    CalendarDesertion(CalendarWorld world, List<FighterId> prescribed, List<String> assumptions, int round) {
        this.world = world;
        this.prescribed = prescribed;
        this.assumptions = assumptions;
        this.round = round;
    }

    List<CalendarLoss> resolve(long missing) {
        for (var type : DesertionOrder.priority(UnitCatalog.V1)) {
            var group = candidates(type);
            while (missing > 0 && !group.isEmpty()) {
                missing -= remove(draw(group));
                group = candidates(type);
            }
            if (missing <= 0) {
                if (cursor != prescribed.size()) {
                    throw new IllegalArgumentException("Лишние выборы дезертиров в раунде " + round);
                }
                return List.copyOf(losses);
            }
        }
        throw new IllegalStateException("Дефицит больше жалования армии");
    }

    private List<CalendarFighter> candidates(com.kniazkov.war.core.unit.UnitType type) {
        return world.forces.owned(world.side).stream().filter(fighter -> fighter.type() == type).toList();
    }

    private CalendarFighter draw(List<CalendarFighter> group) {
        if (cursor < prescribed.size()) {
            var id = prescribed.get(cursor++);
            return group.stream().filter(unit -> unit.id().equals(id)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Нарушена очередь дезертирства: " + id));
        }
        if (group.size() > 1) {
            var message = "Раунд " + round + ": случайный дезертир заменён первым в условной очереди";
            if (!assumptions.contains(message)) {
                assumptions.add(message);
            }
        }
        return group.getFirst();
    }

    private long remove(CalendarFighter fighter) {
        long saved = lose(fighter, PayrollLoss.Cause.DESERTION);
        var cell = fighter.cell();
        var cause = fighter.type() == UnitCatalog.V1.ship() ? PayrollLoss.Cause.SINKING : PayrollLoss.Cause.FALL;
        for (var fallen : CalendarForces.unsupported(world.map(), cell, world.forces.at(cell))) {
            saved += lose(fallen, cause);
        }
        return saved;
    }

    private int lose(CalendarFighter fighter, PayrollLoss.Cause cause) {
        world.forces.remove(fighter.id());
        losses.add(new CalendarLoss(fighter, cause));
        return fighter.type().salary();
    }
}
