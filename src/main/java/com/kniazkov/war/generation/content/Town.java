package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/** Условия одного замка. На малом острове действуют отдельные правила численности и состава. */
record Town(Cell cell, boolean start, boolean port, boolean island, Vicinity vicinity) {
    private static final List<Integer> WEIGHTS = List.of(54, 42, 32, 22, 14, 12, 8, 4, 5, 1, 5, 1);
    private static final List<UnitType> TROOPS = UnitCatalog.V1.all().subList(0, WEIGHTS.size());

    Draft draw(RandomGenerator random) {
        int count = slots(random.nextInt(100));
        var order = new ArrayList<>(island ? TROOPS.subList(7, TROOPS.size()) : TROOPS);
        var pool = new ArrayList<>(order);
        var chosen = new ArrayList<UnitType>();
        for (int i = 0; i < count; i++) {
            int ticket = random.nextInt(pool.stream().mapToInt(this::weight).sum());
            chosen.add(pool.remove(index(pool, ticket)));
        }
        Collections.shuffle(order, random);
        return new Draft(this, chosen, order);
    }

    int slots(int roll) {
        if (island) {
            return roll < 50 ? 2 : 3;
        }
        return start ? slots(roll, 20, 70, 95) : slots(roll, 50, 85, 97);
    }

    private int slots(int roll, int one, int two, int three) {
        if (roll < one) {
            return 1;
        }
        if (roll < two) {
            return 2;
        }
        return port || roll < three ? 3 : 4;
    }

    int weight(UnitType type) {
        return WEIGHTS.get(type.battleOrder() - 1) * (vicinity.favors(type) ? 2 : 1);
    }

    private int index(List<UnitType> pool, int ticket) {
        int i = 0;
        int remaining = ticket;
        while (remaining >= weight(pool.get(i))) {
            remaining -= weight(pool.get(i++));
        }
        return i;
    }
}
