package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.rules.production.ReleasePlanner;
import java.util.Optional;

/** Бесплатные заказы и разовая оплата найма в общей казне. */
final class CalendarOrders {
    private CalendarOrders() {
    }

    static CashFlow order(CalendarWorld world, CalendarAction.Order action) {
        var town = world.ownTown(action.castle());
        if (action.type().isEmpty()) {
            world.towns.put(town.cell(), town.withOrder(Optional.empty()));
        } else {
            var type = action.type().orElseThrow();
            if (world.account.productionBlocked()) {
                throw new IllegalStateException("Новые заказы заблокированы");
            }
            if (!town.products().contains(type)) {
                throw new IllegalArgumentException("Замок не производит этот тип");
            }
            // Повторный выбор уже действующего заказа не платит и не начинает подготовку заново.
            if (town.order().filter(order -> order.type() == type).isEmpty()) {
                world.towns.put(town.cell(), town.withOrder(Optional.of(new ProductionOrder(type))));
            }
        }
        return CashFlow.NONE;
    }

    static CashFlow hire(CalendarWorld world, CalendarEvent event, CalendarAction.Hire action) {
        if (event.moment().round() < TurnState.FIRST_RECRUITMENT_ROUND
                || event.moment().phase() != CalendarMoment.Phase.RECRUITMENT) {
            throw new IllegalArgumentException("Найм доступен только в фазе предложения с пятого раунда");
        }
        if (!world.hired.add(event.moment().round())) {
            throw new IllegalStateException("Предложение в этом раунде уже оплачено");
        }
        var town = world.ownTown(action.castle());
        var offer = action.offer();
        var types = offer.placementOrder(UnitCatalog.V1);
        var cells = ReleasePlanner.INSTANCE.planGroup(world, world.side, town.cell(), types)
                .orElseThrow(() -> new IllegalStateException("Свита не помещается"));
        world.account = world.account.spent(offer.price());
        for (int index = 0; index < types.size(); index++) {
            world.forces.add(new FighterId.Arrival(event.id(), index), types.get(index), world.side, cells.get(index));
        }
        return new CashFlow(0, 0, offer.price(), 0);
    }
}
