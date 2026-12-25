package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.Siege;
import java.util.ArrayList;
import java.util.Map;

/** Срок начала подготовки удара. Считает выплаты только по открытой собственной экономике. */
record Campaign(Map<Cell, Siege> sites, int round, int shortage) {
    static final Campaign EMPTY = new Campaign(Map.of(), 0, Integer.MAX_VALUE);
    private static final int PATIENCE = 3;
    private static final int HORIZON = 5;

    Campaign {
        sites = Map.copyOf(sites);
    }

    static Campaign of(PlayerPosition player) {
        if (player.sieges().isEmpty()) {
            return EMPTY;
        }
        return new Campaign(player.sieges(), player.round(), deficit(player.inspection()));
    }

    boolean active(Cell site) {
        return due(site, HORIZON - 1);
    }

    boolean due(Cell site, int preparation) {
        var contact = sites.get(site);
        return contact != null && (contact.elapsed(round) >= PATIENCE || contact.repulses() >= 2
                || preparation + 1 >= shortage);
    }

    private static long salaries(Inspection view) {
        long total = 0;
        for (var site : view.ownStackCells()) {
            for (var unit : view.ownStack(site).orElseThrow().units()) {
                total += unit.type().salary();
            }
        }
        return total;
    }

    private static int deficit(Inspection view) {
        long balance = -salaries(view);
        var orders = new ArrayList<ProductionOrder>();
        for (var cell : view.ownCastleCells()) {
            var town = view.ownCastle(cell).orElseThrow();
            balance += town.tax();
            town.order().ifPresent(orders::add);
        }
        long gold = view.gold();
        for (int delay = 1; delay <= HORIZON; delay++) {
            for (var order : orders) {
                int since = delay - Math.max(1, order.remainingRounds());
                if (since >= 0 && since % order.type().productionTime().orElseThrow() == 0) {
                    balance -= order.type().salary();
                }
            }
            if (balance < 0 && gold < -balance) {
                return delay;
            }
            gold += balance;
        }
        return Integer.MAX_VALUE;
    }
}
