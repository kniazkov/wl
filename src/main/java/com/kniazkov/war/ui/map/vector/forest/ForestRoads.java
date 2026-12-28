package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RoadLine;
import com.kniazkov.war.ui.map.vector.mountain.MountainRoads;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

/** Та же конечная геометрия настоящей дороги, которая участвует в проекции скал. */
final class ForestRoads {
    static final double CELL = RasterScale.CELL_PIXELS;
    private static final double CLEARANCE = 9.2;
    private final LandscapeGeometry geometry;
    private final MountainRoads index;
    private final List<Line> lines;

    ForestRoads(LandscapeGeometry geometry, List<? extends RoadLine> source) {
        this.geometry = geometry;
        var sorted = new TreeSet<>(Comparator.comparing(Line::from, Cell.ROW_ORDER)
                .thenComparing(Line::to, Cell.ROW_ORDER));
        for (var road : source) {
            ForestRandom.checkpoint();
            sorted.add(Line.canonical(road));
        }
        lines = List.copyOf(sorted);
        index = new MountainRoads(geometry, lines);
    }

    List<Line> lines() {
        return lines;
    }

    Optional<ForestCandidate> allowed(ForestCandidate point, boolean sapling) {
        double x = point.x() * CELL;
        double y = point.y() * CELL;
        var nearest = index.count() == 0 ? Optional.<MountainRoads.Nearest>empty() : index.nearest(x, y);
        if (nearest.isEmpty()) {
            // В неполном входном описании не придумываем ось дороги. Такая
            // дорожная клетка целиком закрыта для посадки.
            return geometry.hasRoad(point.owner()) ? Optional.empty() : Optional.of(point);
        }
        var n = nearest.orElseThrow();
        if (n.squaredDistance() < CLEARANCE * CLEARANCE) {
            return Optional.empty();
        }
        if (!sapling && n.squaredDistance() < 29 * 29 && y > n.y()) {
            // Только ближняя экранная сторона фактической полосы; для строго
            // вертикального участка нет положительного смещения по Y.
            return Optional.of(point.adjusted(1.04 - .16 * Math.cos(x * .095 + y * .029)));
        }
        return Optional.of(point);
    }

    record Line(Cell from, Cell to) implements RoadLine {
        static Line canonical(RoadLine road) {
            return Cell.ROW_ORDER.compare(road.from(), road.to()) <= 0 ? new Line(road.from(), road.to())
                    : new Line(road.to(), road.from());
        }
    }
}
