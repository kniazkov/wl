package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.content.Flow.Edge;
import com.kniazkov.war.generation.content.Flow.Node;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** Подбор списков с нижними границами по типам и точными квотами слонов отдельно для стартов и нейтралов. */
final class Production {
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    private record Supply(Node node, Edge required, Edge extra) {
    }

    private record Choice(Cell castle, UnitType type, Edge edge) {
    }

    private final Flow flow = new Flow();
    private final Node spare = flow.node();
    private final Map<UnitType, Supply> supplies = new HashMap<>();
    private final List<Choice> choices = new ArrayList<>();
    private final Map<Cell, UnitType> fixed;
    private final Supply starting;
    private final Supply neutral;
    private final Edge free;
    private final long change;

    Production(List<Draft> drafts, Map<Cell, UnitType> flights, int elephants, int atStart, RandomGenerator random) {
        fixed = Map.copyOf(flights);
        change = 4L * drafts.size() + 1;
        starting = elephants(atStart);
        neutral = elephants(elephants - atStart);
        int required = elephants;
        var types = new ArrayList<>(TYPES.all().subList(0, 11));
        Collections.shuffle(types, random);
        for (var type : types) {
            var node = flow.node();
            int minimum = fixed.containsValue(type) ? 0 : 1;
            required += minimum;
            var demand = flow.source.link(node, minimum, 0);
            supplies.put(type, new Supply(node, demand, spare.link(node, drafts.size(), 0)));
        }
        int slots = drafts.stream().mapToInt(d -> d.drawn().size()).sum() - fixed.size();
        free = flow.source.link(spare, Math.max(0, slots - required), 0);
        spare.link(flow.sink, Math.max(0, required - slots), 0);
        var order = new ArrayList<>(drafts);
        Collections.shuffle(order, random);
        order.forEach(this::connect);
    }

    Optional<Map<Cell, List<UnitType>>> solve() {
        if (!flow.complete()) {
            return Optional.empty();
        }
        Map<Cell, List<UnitType>> result = new HashMap<>();
        fixed.forEach((cell, type) -> result.computeIfAbsent(cell, key -> new ArrayList<>()).add(type));
        for (var choice : choices) {
            if (!choice.edge().available()) {
                result.computeIfAbsent(choice.castle(), key -> new ArrayList<>()).add(choice.type());
            }
        }
        return Optional.of(result);
    }

    private Supply elephants(int count) {
        var node = flow.node();
        return new Supply(node, flow.source.link(node, count, 0), spare.link(node, 0, 0));
    }

    private void connect(Draft draft) {
        var town = draft.town();
        var castle = flow.node();
        var pinned = fixed.get(town.cell());
        int count = draft.drawn().size();
        var seats = castle.link(flow.sink, pinned == null ? count : count - 1, 0);
        // Лишнее место замыкает путь через общий резерв. Оно дороже всех правок исходных списков.
        castle.link(spare, (town.port() ? 3 : 4) - count, change * change);
        for (var type : draft.order()) {
            if (type == pinned) {
                continue;
            }
            Supply supply = supply(town, type);
            boolean original = draft.drawn().contains(type);
            long price = original ? 0 : price(town, type);
            var edge = supply.node().link(castle, 1, price);
            choices.add(new Choice(town.cell(), type, edge));
            if (original && seats.available() && reserve(supply)) {
                edge.use();
                seats.use();
            }
        }
    }

    // Даже все местные предпочтения вместе не перевешивают сохранение ещё одной исходной пары.
    private long price(Town town, UnitType type) {
        return town.vicinity().favors(type) ? change : change + 1;
    }

    private Supply supply(Town town, UnitType type) {
        if (type == TYPES.elephant()) {
            return town.start() ? starting : neutral;
        }
        return supplies.get(type);
    }

    // Сразу проводим бесплатные пути. Поиск нужен только для недостающих типов и перестановок.
    private boolean reserve(Supply supply) {
        if (supply.required().available()) {
            supply.required().use();
            return true;
        }
        if (supply.extra().available() && free.available()) {
            free.use();
            supply.extra().use();
            return true;
        }
        return false;
    }
}
