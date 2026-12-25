package com.kniazkov.war.ai.knights;

import com.kniazkov.war.ai.tactics.RuinsForecast;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import com.kniazkov.war.rules.movement.TravelTime;
import java.util.List;
import java.util.OptionalInt;

/** Ближайшая задача рыцаря по действующему приказу его группы. */
record KnightTask(boolean field, boolean flight, boolean movement, double rescue) {
    static KnightTask of(Inspection view, OwnStackView stack, Unit knight) {
        for (var order : stack.orders()) {
            if (order.members().contains(knight.id())) {
                var group = stack.units().stream().filter(unit -> order.members().contains(unit.id())).toList();
                var target = order.destination();
                boolean encounter = view.castle(target).isPresent() || view.stack(target).isPresent()
                        || view.ruins(target).filter(info -> info != RuinsInspectionView.TAKEN).isPresent();
                var route = new Route(view, group, order, encounter);
                double saved = danger(view, target, group, knight)
                        * (knight.strength() + 2 - Bonus.INVULNERABILITY.value());
                return new KnightTask(true, route.needs(knight, Bonus.FLIGHT), route.needs(knight, Bonus.MOVEMENT),
                        saved);
            }
        }
        return new KnightTask(view.ownCastle(stack.cell()).isEmpty(), false, false, 0);
    }

    /** Сравниваем риск для единственного рыцаря в приказе при одинаковом исходном снаряжении. */
    private static double danger(Inspection view, Cell target, List<Unit> group, Unit knight) {
        if (group.stream().filter(unit -> unit.type().canCarryBonuses()).count() != 1
                || !view.map().hasGround(target)) {
            return 0;
        }
        var bare = knight.withBonuses(List.of());
        var units = group.stream().map(unit -> unit.id().equals(knight.id()) ? bare : unit).toList();
        var ruins = view.ruins(target).filter(info -> info != RuinsInspectionView.TAKEN);
        if (ruins.isPresent()) {
            int sites = view.map().objects(MapObject.Type.RUINS).size();
            return 1 - RuinsForecast.estimate(bare, units, ruins.orElseThrow(), sites).victory();
        }
        var defenders = view.castle(target).map(town -> BattleLine.visible(town.garrison(), town.fortification()))
                .or(() -> view.stack(target).map(stack -> BattleLine.visible(stack.types(), 0)));
        if (defenders.isEmpty()) {
            return 0;
        }
        var wave = BattleLine.own(units, OptionalInt.empty());
        return 1 - BattleEstimate.calculate(List.of(wave), defenders.orElseThrow()).victory().doubleValue();
    }

    /** Не снимаем с рыцаря предмет, без которого группа не пройдёт маршрут в прежний срок. */
    private record Route(Inspection view, List<Unit> group, MoveOrder order, boolean encounter) {
        boolean needs(Unit knight, Bonus bonus) {
            if (!knight.bonuses().contains(bonus)) {
                return false;
            }
            var without = knight.withBonuses(knight.bonuses().stream().filter(item -> item != bonus).toList());
            var alternative = group.stream().map(unit -> unit.id().equals(knight.id()) ? without : unit).toList();
            return delay(alternative) > delay(group);
        }

        private int delay(List<Unit> units) {
            return TravelTime.delay(view.map(), UnitCatalog.V1, units, order, encounter).orElse(Integer.MAX_VALUE);
        }
    }

    boolean pinned(Bonus bonus) {
        return bonus == Bonus.FLIGHT && flight || bonus == Bonus.MOVEMENT && movement;
    }

    int benefit(Bonus bonus) {
        if (field) {
            return bonus.command() + (bonus == Bonus.FLIGHT || bonus == Bonus.MOVEMENT ? bonus.value() : 0);
        }
        return bonus.defense() + (bonus == Bonus.PRODUCTION ? bonus.value() : 0);
    }
}
