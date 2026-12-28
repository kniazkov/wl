package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.List;
import java.util.function.Predicate;

/** Наземные попытки одного лесного участка, включая два компактных исходных образца. */
final class ForestStand {
    private static final List<Slot> OPEN = List.of(
            new Slot(0, -5, 1, 10), new Slot(-8, 0, .96, 4), new Slot(8, 1, 1.12, 12),
            new Slot(14, 8, .83, 0), new Slot(-13, 9, .83, 14), new Slot(-3, 8, 1.12, 17),
            new Slot(5, 12, .87, 1), new Slot(-8, 15, .64, 6), new Slot(13, 14, .45, 7));
    private static final List<Slot> BASIN = List.of(
            new Slot(1, -3, 1.05, 14), new Slot(-7, 2, 1, 17), new Slot(9, 3, .8, 4),
            new Slot(-11, 7, .73, 6), new Slot(6, 9, 1.08, 16), new Slot(-2, 10, .85, 13),
            new Slot(-8, 12, .57, 9));
    private static final double CELL = ForestRoads.CELL;
    private final ForestConstraints constraints;
    private final Cell owner;
    private final ForestRandom random;

    ForestStand(ForestConstraints constraints, LandscapeGeometry geometry, Cell owner) {
        this.constraints = constraints;
        this.owner = owner;
        random = new ForestRandom(geometry, owner, 0, 0);
    }

    void isolated(Predicate<ForestCandidate> place) {
        boolean basin = constraints.basin(owner);
        var slots = basin ? BASIN : OPEN;
        int count = 0;
        for (var slot : slots) {
            var point = ForestCandidate.at(owner.x() * CELL + 18 + slot.x(),
                    owner.y() * CELL + 18 + slot.y(), slot.scale() * (basin ? .89 : 1), slot.type());
            if (place.test(point)) {
                count++;
            }
        }
        // Дорога или площадка может сделать один из фиксированных слотов
        // недоступным. Делаем ограниченные попытки набрать недостающее, но
        // географические запреты и расстояния никогда не ослабляем.
        trials(place, slots.size() - count);
    }

    void dense(Predicate<ForestCandidate> place) {
        trials(place, 65);
    }

    private void trials(Predicate<ForestCandidate> place, int limit) {
        int count = 0;
        for (int t = 0; t < 65 && count < limit; t++) {
            double x = owner.x() * CELL + random.next() * CELL;
            double y = owner.y() * CELL + random.next() * CELL;
            if (!edge(x, y)) {
                continue;
            }
            double scale = .81 + random.next() * .39;
            boolean pine = random.next() < .37 + .24 * Math.sin(x * .043 + y * .06);
            int type = (pine ? TreeCatalog.FAMILY_SIZE : 0) + (int) (random.next() * TreeCatalog.FAMILY_SIZE);
            if (place.test(ForestCandidate.at(x, y, scale, type))) {
                count++;
            }
        }
    }

    private boolean edge(double x, double y) {
        double dx = x - owner.x() * CELL - 18;
        double dy = y - owner.y() * CELL - 18;
        int i = owner.x();
        int j = owner.y();
        if (!constraints.forest(i, j - 1) && dy < -8 + random.next() * 4) {
            return false;
        }
        if (!constraints.forest(i, j + 1) && dy > 17) {
            return false;
        }
        return (constraints.forest(i - 1, j) || dx >= -15) && (constraints.forest(i + 1, j) || dx <= 15);
    }

    private record Slot(int x, int y, double scale, int type) {
    }
}
