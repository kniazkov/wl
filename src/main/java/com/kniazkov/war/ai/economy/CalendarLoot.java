package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.rules.production.ReleasePlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Учитывает только конкретную полученную в ветви награду, не сам шанс обследования. */
final class CalendarLoot {
    private CalendarLoot() {
    }

    static CashFlow apply(CalendarWorld world, CalendarEvent event, CalendarAction.Loot action) {
        var site = world.site(action.ruin());
        var knight = world.forces.require(action.knight());
        if (knight.owner() != world.side || !knight.type().canCarryBonuses()
                || world.map().objectAt(site).filter(object -> object.type() == MapObject.Type.RUINS).isEmpty()
                || world.knownRewards.containsKey(site) && !world.knownRewards.get(site).equals(action.reward())
                || !world.taken.add(site)) {
            throw new IllegalArgumentException("Неверная или уже полученная награда руин");
        }
        return switch (action.reward()) {
            case GoldReward gold -> credit(world, gold.amount());
            case BonusReward bonus -> give(world, knight, bonus.bonus());
            case UnitsReward units -> place(world, event.id(), site, units);
        };
    }

    private static CashFlow credit(CalendarWorld world, int amount) {
        world.account = world.account.credited(amount);
        return new CashFlow(0, amount, 0, 0);
    }

    private static CashFlow give(CalendarWorld world, CalendarFighter knight, Bonus bonus) {
        var items = new ArrayList<>(knight.bonuses().orElse(List.of()));
        items.add(bonus);
        world.forces.put(new CalendarFighter(knight.id(), knight.type(), knight.owner(), knight.cell(),
                Optional.of(items)));
        return CashFlow.NONE;
    }

    private static CashFlow place(CalendarWorld world, String id, com.kniazkov.war.core.map.Cell site,
                                  UnitsReward units) {
        for (int index = 0; index < units.count(); index++) {
            var cell = ReleasePlanner.INSTANCE.atRuins(world, world.side, site, units.type());
            if (cell.isEmpty()) {
                break;
            }
            world.forces.add(new FighterId.Arrival(id, index), units.type(), world.side, cell.orElseThrow());
        }
        return CashFlow.NONE;
    }
}
