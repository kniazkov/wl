package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bag;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Правила размещения вещей на карте. У мешка и стека в одном месте общий ключ.
 */
final class BagPlacement {
    private BagPlacement() {
    }

    static Map<Cell, Bag> initial(Map<Cell, CastleState> castles) {
        var result = new HashMap<Cell, Bag>();
        castles.forEach((cell, castle) -> castle.spec().initialArtifact()
                .ifPresent(bonus -> result.put(cell, new Bag(List.of(bonus)))));
        return Map.copyOf(result);
    }

    static void validate(WorldMap map, Map<Cell, Bag> bags) {
        for (Cell cell : bags.keySet()) {
            if (!StackSite.at(map, cell).origin().equals(cell) || !map.hasGround(cell)) {
                throw new IllegalArgumentException("Недопустимое место мешка " + cell);
            }
        }
    }

    static Map<Cell, Bag> afterLoss(WorldMap map, Map<Cell, Bag> bags, Optional<Cell> site, List<Bonus> bonuses) {
        if (bonuses.isEmpty() || site.isEmpty() || !map.hasGround(site.orElseThrow())) {
            return bags;
        }
        Cell cell = site.orElseThrow();
        var items = new ArrayList<>(contents(bags, cell));
        items.addAll(bonuses);
        return replace(bags, cell, items);
    }

    static Map<Cell, Bag> afterElimination(WorldState state, Set<Cell> sites) {
        var snapshot = state.snapshot();
        var result = new HashMap<>(snapshot.bags());
        for (Cell cell : sites) {
            if (state.map().hasGround(cell)) {
                var stack = snapshot.deployment().at(cell).orElseThrow();
                var dropped = stack.members().stream().map(snapshot.units()::require)
                        .flatMap(unit -> unit.bonuses().stream()).toList();
                if (!dropped.isEmpty()) {
                    var items = new ArrayList<>(contents(result, cell));
                    items.addAll(dropped);
                    result.put(cell, new Bag(items));
                }
            }
        }
        return result;
    }

    static List<Bonus> contents(Map<Cell, Bag> bags, Cell cell) {
        Bag bag = bags.get(cell);
        return bag == null ? List.of() : bag.bonuses();
    }

    static Map<Cell, Bag> replace(Map<Cell, Bag> bags, Cell cell, List<Bonus> items) {
        var result = new HashMap<>(bags);
        if (items.isEmpty()) {
            result.remove(cell);
        } else {
            result.put(cell, new Bag(items));
        }
        return Map.copyOf(result);
    }
}
