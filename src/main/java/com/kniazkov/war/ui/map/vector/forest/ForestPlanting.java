package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RoadLine;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import java.util.ArrayList;
import java.util.List;

/** Каноническая мировая посадка: один раз на карту, независимо от камеры, блоков и работы игры. */
public final class ForestPlanting {
    private ForestPlanting() {
    }

    /**
     * Создаёт неизменяемые экземпляры общих образцов с полным пространственным
     * охватом и порядком глубины. Не создаёт пиксельных буферов мира.
     * @param geometry исходная география
     * @param source существующие конечные отрезки дорожного художника
     * @return все посадки в глобальном порядке дерева и основания
     */
    public static List<VectorFigure> figures(LandscapeGeometry geometry, List<? extends RoadLine> source) {
        return new Builder(geometry, source).build();
    }

    private static final class Builder {
        private final LandscapeGeometry geometry;
        private final ForestConstraints constraints;
        private final ForestRoads roads;
        private final ForestBins bins;
        private final int[] slots;
        private final List<VectorFigure> trees = new ArrayList<>();

        Builder(LandscapeGeometry geometry, List<? extends RoadLine> source) {
            this.geometry = geometry;
            constraints = new ForestConstraints(geometry);
            roads = new ForestRoads(geometry, source);
            bins = new ForestBins(geometry.size());
            slots = new int[geometry.size() * geometry.size()];
        }

        List<VectorFigure> build() {
            // Резервируем компактные рощи первыми, иначе случайная посадка
            // соседнего массива могла бы вытеснить заметную одиночную клетку.
            // Внутри каждой стадии порядок всегда мировой, по строкам.
            stands(true);
            stands(false);
            var verge = new ForestVerge(geometry);
            for (var line : roads.lines()) {
                ForestRandom.checkpoint();
                verge.add(line, point -> place(point, point.owner()));
            }
            var primary = List.copyOf(trees);
            for (var tree : primary) {
                ForestRandom.checkpoint();
                sapling(tree);
            }
            return trees.stream().sorted(VectorFigure.ORDER).toList();
        }

        private void stands(boolean isolated) {
            for (int y = 0; y < geometry.size(); y++) {
                ForestRandom.checkpoint();
                for (int x = 0; x < geometry.size(); x++) {
                    var owner = new Cell(x, y);
                    if (constraints.forest(x, y) && isolated == constraints.isolated(owner)) {
                        var stand = new ForestStand(constraints, geometry, owner);
                        if (isolated) {
                            stand.isolated(point -> place(point, owner));
                        } else {
                            stand.dense(point -> place(point, owner));
                        }
                    }
                }
            }
        }

        private boolean place(ForestCandidate point, Cell owner) {
            if (!geometry.contains(owner) || !point.owner().equals(owner)
                    || !constraints.forest(owner.x(), owner.y())) {
                return false;
            }
            var adjusted = roads.allowed(point, false);
            if (adjusted.isEmpty()) {
                return false;
            }
            var candidate = adjusted.orElseThrow();
            if (!constraints.allowed(candidate, owner) || !bins.fits(candidate, false)) {
                return false;
            }
            int slot = slots[owner.y() * geometry.size() + owner.x()]++;
            add(candidate.figure(owner, ForestFootprint.ordinal(slot, candidate.foreground())));
            return true;
        }

        private void sapling(VectorFigure parent) {
            var owner = parent.owner();
            var random = new ForestRandom(geometry, owner, 2, parent.ordinal());
            if (random.next() >= .42) {
                return;
            }
            double x = parent.x() * ForestRoads.CELL + random.next() * 9 - 4;
            double y = parent.y() * ForestRoads.CELL + random.next() * 2;
            double scale = .23 + random.next() * .25;
            int sample = (int) (random.next() * TreeCatalog.FAMILY_SIZE);
            var candidate = ForestCandidate.at(x, y, scale, sample);
            if (constraints.allowed(candidate, owner) && roads.allowed(candidate, true).isPresent()
                    && bins.fits(candidate, true)) {
                add(candidate.figure(owner, parent.ordinal() | 1));
            }
        }

        private void add(VectorFigure figure) {
            trees.add(figure);
            bins.add(figure);
        }
    }
}
