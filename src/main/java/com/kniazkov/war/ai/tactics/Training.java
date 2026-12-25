package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.unit.UnitType;

/** Сроки выпуска с неизменным составом рыцарей. Смена заказа теряет уже вложенные раунды. */
record Training(UnitType type, int first, int interval, int spent) {
    static Training of(ProductionOrder order, int bonuses) {
        int repeat = duration(new ProductionOrder(order.type()), bonuses);
        return new Training(order.type(), duration(order, bonuses), repeat, order.spentRounds());
    }

    private static int duration(ProductionOrder order, int bonuses) {
        return order.ready() ? 1 : 1 + order.advance(bonuses).remainingRounds();
    }

    int count(int delay) {
        return delay < first ? 0 : 1 + (delay - first) / interval;
    }

    /** Жалование с раунда появления каждого воина по указанную выплату включительно. */
    long wages(int delay, int limit) {
        long payments = 0;
        int ready = Math.min(count(delay), limit);
        for (int i = 1; i <= ready; i++) {
            payments += delay - release(i) + 1;
        }
        return payments * type.salary();
    }

    int release(int number) {
        return first + (number - 1) * interval;
    }
}
