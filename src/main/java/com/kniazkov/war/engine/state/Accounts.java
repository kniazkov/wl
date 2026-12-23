package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import java.util.EnumMap;
import java.util.Map;

/**
 * Казна участников партии. На фрагменте карты сторона может впервые появиться вместе с воином.
 * При утрате замка или последнего воина её запись сохраняется.
 */
final class Accounts {
    private Accounts() {
    }

    static Map<Side, SideEconomy> initial(Deployment deployment, UnitRegistry units) {
        var entries = new EnumMap<Side, SideEconomy>(Side.class);
        for (Side side : Side.values()) {
            for (var cell : deployment.castlesOf(side)) {
                deployment.castle(cell).knownTo().forEach(owner -> entries.put(owner, SideEconomy.INITIAL));
            }
        }
        units.stream().forEach(unit -> {
            if (unit.owner() instanceof Side side) {
                entries.put(side, SideEconomy.INITIAL);
            }
        });
        return Map.copyOf(entries);
    }

    static Map<Side, SideEconomy> include(Map<Side, SideEconomy> entries, Owner owner) {
        if (owner instanceof Side side && !entries.containsKey(side)) {
            return replace(entries, side, SideEconomy.INITIAL);
        }
        return entries;
    }

    static Map<Side, SideEconomy> replace(Map<Side, SideEconomy> entries, Side side, SideEconomy next) {
        if (next.equals(entries.get(side))) {
            return entries;
        }
        var copy = new EnumMap<Side, SideEconomy>(Side.class);
        copy.putAll(entries);
        copy.put(side, next);
        return Map.copyOf(copy);
    }

    static SideEconomy require(WorldSnapshot snapshot, Side side) {
        SideEconomy account = snapshot.economies().get(side);
        if (account == null) {
            throw new IllegalArgumentException("Для стороны не задана казна " + side);
        }
        return account;
    }

    static void validate(WorldSnapshot snapshot) {
        Deployment deployment = snapshot.deployment();
        for (Side side : Side.values()) {
            for (var cell : deployment.castlesOf(side)) {
                if (require(snapshot, side).productionBlocked() && deployment.castle(cell).order().isPresent()) {
                    throw new IllegalArgumentException("Заказ во время блокировки производства " + cell);
                }
            }
        }
        snapshot.libraryAccess().forEach(side -> require(snapshot, side));
    }
}
