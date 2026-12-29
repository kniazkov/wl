package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверки мирового маршрута на прямой, повороте, слиянии и настоящем устье. */
final class RiverStreakAxisTest {
    @Test
    void canonicalWalkerCrossesSectionsAndNeverJumpsOnMixedGraph() {
        var builder = RiverCases.mixed();
        RiverCases.river(builder, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        builder.terrain(new Cell(15, 17), Terrain.WATER);
        var perspective = new RiverPerspective(RiverCases.geometry(builder.build()));
        int tested = 0;
        for (int owner = 0; owner < perspective.geometry().sectionSlots(); owner++) {
            var course = new RiverSectionCourse(perspective, owner);
            for (int i = 1; i < course.size() - 2; i++) {
                verifyWalk(course.start(i), perspective);
                tested++;
            }
        }
        assertTrue(tested > 500);
    }

    private static void verifyWalk(RiverStreakCourse.Walk walk, RiverPerspective perspective) {
        var first = walk.at(0);
        var middle = walk.at(8);
        var last = walk.at(16);
        assertEquals(1, Math.hypot(first.dx(), first.dy()), 1e-12);
        assertEquals(1, Math.hypot(middle.dx(), middle.dy()), 1e-12);
        assertEquals(1, Math.hypot(last.dx(), last.dy()), 1e-12);
        assertTrue(Math.hypot(middle.x() - first.x(), middle.y() - first.y()) <= 9 + 1e-9);
        assertTrue(Math.hypot(last.x() - middle.x(), last.y() - middle.y()) <= 9 + 1e-9);
        // Ни один отсчёт не перескакивает на соседний, географически
        // несвязанный рукав, а остаётся на принятой геометрии.
        for (var point : new RiverStreakPoint[]{first, middle, last}) {
            assertTrue(perspective.sample(point.x(), point.y()).distance() >= 0);
        }
    }

    @Test
    void actualLinearSectionContinuesAtItsCanonicalEndNotAcrossDryCell() {
        var builder = new WorldMapBuilder(64);
        RiverCases.river(builder, 5, 5, 6, 5, 7, 5, 8, 5);
        builder.terrain(new Cell(9, 5), Terrain.WATER);
        var perspective = new RiverPerspective(RiverCases.geometry(builder.build()));
        int owner = 5 * 64 + 6;
        var course = new RiverSectionCourse(perspective, owner);
        assertTrue(course.size() >= 32);
        int crossing = 0;
        for (int i = 1; i < course.size() - 2; i++) {
            var start = course.start(i);
            var a = start.at(0);
            var b = start.at(16);
            // Канонический корень — первая мировая вершина по y,x.
            // Из-за извилины даже на прямой он может оказаться внутри
            // русла; нельзя предполагать физическое направление вправо.
            assertTrue(Math.hypot(b.x() - a.x(), b.y() - a.y()) <= 18 + 1e-9);
            assertTrue(b.x() >= 5 * 36 && b.x() <= 9 * 36 + 6);
            assertTrue(perspective.sample(b.x(), b.y()).distance() >= 0);
            if (b.x() > 7 * 36 || b.x() < 6 * 36) {
                crossing++;
            }
        }
        assertTrue(crossing > 0);
    }
}
