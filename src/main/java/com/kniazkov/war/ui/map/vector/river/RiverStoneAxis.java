package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Направление струи по той же канонической хорде и метрике, что у продольного следа #334. */
final class RiverStoneAxis {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private final RiverPerspective perspective;

    RiverStoneAxis(RiverPerspective perspective) {
        this.perspective = perspective;
    }

    boolean river(RiverStoneCandidate stone) {
        var geography = perspective.geometry().topology().geography();
        var cell = new Cell((int) Math.floor(stone.x() / CELL), (int) Math.floor(stone.y() / CELL));
        return geography.contains(cell) && geography.terrain(cell) == Terrain.RIVER;
    }

    double direction(RiverStoneCandidate stone) {
        // В мокром центре исходный turn читается в ближайшем целом узле.
        int x = Math.toIntExact(Math.round(stone.x()));
        int y = Math.toIntExact(Math.round(stone.y()));
        var graph = perspective.geometry().topology();
        int size = graph.geography().size();
        int col = Math.floorDiv(x, CELL);
        int row = Math.floorDiv(y, CELL);
        var search = new Search(x, y, perspective);
        for (int j = Math.max(0, row - 1); j < Math.min(size, row + 2); j++) {
            for (int i = Math.max(0, col - 1); i < Math.min(size, col + 2); i++) {
                RiverCancellation.check();
                int owner = graph.owner(j * size + i);
                var section = perspective.geometry().section(owner);
                if (section != null) {
                    for (int c = 0; c < section.chords(); c++) {
                        search.consider(section, owner, c);
                    }
                }
            }
        }
        return search.angle;
    }

    private static final class Search {
        private final int x;
        private final int y;
        private final RiverPerspective perspective;
        private double best = -Double.MAX_VALUE;
        private double angle;

        Search(int x, int y, RiverPerspective perspective) {
            this.x = x;
            this.y = y;
            this.perspective = perspective;
        }

        void consider(RiverSection section, int owner, int number) {
            var a = section.point(number, false);
            var b = section.point(number, true);
            double vx = b.x() - a.x();
            double vy = b.y() - a.y();
            double length = Math.hypot(vx, vy);
            double dx = length == 0 ? 1 : vx / length;
            double dy = length == 0 ? 0 : vy / length;
            // Выбор хорды выполняется в исходном порядке её концов:
            // обратный расчёт расстояния даёт иной последний бит на стыках.
            // Только после выбора определяем направление по метрике #334.
            double s = Math.clamp((x - a.x()) * dx + (y - a.y()) * dy, 0, length);
            double u = x - a.x() - s * dx;
            double v = y - a.y() - s * dy;
            double fraction = length == 0 ? 0 : s / length;
            double radius = a.radius() + fraction * (b.radius() - a.radius());
            double signed = radius * RiverPerspectiveProjection.width(dy) - Math.hypot(u, v);
            if (signed > best) {
                best = signed;
                var direction = RiverStreakChord.of(perspective, owner, number).at(0);
                angle = Math.atan2(direction.dy(), direction.dx());
            }
        }
    }
}
