package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** Предварительное обеспечение перелётов. Захват нейтральной цели ещё требует проверки по гарнизону. */
final class Flights {
    private final List<Draft> order;
    private final Map<Cell, UnitType> fixed = new HashMap<>();

    Flights(List<Draft> drafts, RandomGenerator random) {
        order = new ArrayList<>(drafts);
        Collections.shuffle(order, random);
    }

    Map<Cell, UnitType> assign(Map<Cell, List<Cell>> alternatives) {
        for (var draft : order) {
            var targets = alternatives.get(draft.town().cell());
            if (targets != null) {
                reserve(draft, targets);
            }
        }
        return Map.copyOf(fixed);
    }

    private void reserve(Draft start, List<Cell> targets) {
        if (targets.isEmpty() || hasFlyer(start)) {
            pin(start);
        } else if (targets.stream().noneMatch(fixed::containsKey)) {
            var nearby = order.stream().filter(d -> targets.contains(d.town().cell())).toList();
            pin(nearby.stream().filter(this::hasFlyer).findFirst().orElseGet(nearby::getFirst));
        }
    }

    private boolean hasFlyer(Draft draft) {
        return draft.drawn().stream().anyMatch(UnitType::canFly);
    }

    private void pin(Draft draft) {
        var type = draft.drawn().stream().filter(UnitType::canFly).findFirst()
                .orElseGet(() -> draft.order().stream().filter(UnitType::canFly).findFirst().orElseThrow());
        fixed.put(draft.town().cell(), type);
    }
}
