package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.view.Inspection;

/** Остатки золота всей стороны после каждой выплаты при неизменных налогах и составе армии. */
final class Payroll {
    private final long[] gold;

    Payroll(Inspection view, int horizon) {
        long balance = 0;
        for (var site : view.ownStackCells()) {
            for (var unit : view.ownStack(site).orElseThrow().units()) {
                balance -= unit.type().salary();
            }
        }
        for (var site : view.ownCastleCells()) {
            balance += view.ownCastle(site).orElseThrow().tax();
        }
        gold = new long[horizon + 1];
        gold[0] = view.gold();
        for (int delay = 1; delay <= horizon; delay++) {
            gold[delay] = gold[delay - 1] + balance;
        }
    }

    /** Пустая казна и нулевой баланс до предполагаемого сокращения гарнизона. */
    Payroll(int saving, int horizon) {
        gold = new long[horizon + 1];
        for (int delay = 1; delay <= horizon; delay++) {
            gold[delay] = (long) delay * saving;
        }
    }

    long after(int delay) {
        return gold[delay];
    }

    boolean affords(Training order, int count) {
        // Отсчитываем срок от начала заказа. Иначе при тех же доходах уже завтра боец станет «слишком дорогим».
        int last = Math.max(order.first(), gold.length - 1 - order.spent());
        for (int delay = 1; delay <= Math.min(last, gold.length - 1); delay++) {
            if (order.wages(delay, count) > gold[delay]) {
                return false;
            }
        }
        return true;
    }

    void reserve(Training order, int count) {
        for (int delay = 1; delay < gold.length; delay++) {
            gold[delay] -= order.wages(delay, count);
        }
    }
}
