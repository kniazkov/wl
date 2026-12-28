package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.function.Consumer;

/** Дополнительные разреженные посадки у ближней стороны реальных конечных отрезков. */
final class ForestVerge {
    private static final double CELL = ForestRoads.CELL;
    private final LandscapeGeometry geometry;

    ForestVerge(LandscapeGeometry geometry) {
        this.geometry = geometry;
    }

    void add(ForestRoads.Line line, Consumer<ForestCandidate> place) {
        var random = new ForestRandom(geometry, line.from(), 1, line.to().y() * geometry.size() + line.to().x());
        double x = line.from().x() * CELL + 18;
        double y = line.from().y() * CELL + 18;
        double dx = line.to().x() * CELL + 18 - x;
        double dy = line.to().y() * CELL + 18 - y;
        double length = Math.hypot(dx, dy);
        var normal = Normal.forLine(dx, dy, length);
        // Если единственная дорожная клетка представлена точкой, создаём
        // лишь одну возможную посадку по +Y, не бесконечный отрезок.
        for (double at = length == 0 ? 0 : 4; at <= length; at += 8 + random.next() * 5) {
            double t = length == 0 ? 0 : at / length;
            double side = 9.3 + random.next() * 2.5;
            double px = x + dx * t + normal.x() * side;
            double py = y + dy * t + normal.y() * side;
            if (Math.sin(px * .095 + 1.3) >= -.55) {
                place.accept(ForestCandidate.at(px, py, 1 + random.next() * .24,
                        (int) (random.next() * TreeCatalog.size())));
            }
        }
    }

    private record Normal(double x, double y) {
        static Normal forLine(double dx, double dy, double length) {
            if (length == 0) {
                return new Normal(0, 1);
            }
            double x = -dy / length;
            double y = dx / length;
            // При равенстве для вертикальной дороги выбираем +X.
            return y < 0 || y == 0 && x < 0 ? new Normal(-x, -y) : new Normal(x, y);
        }
    }
}
