package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимая проверка метрики рёбер и канонического начала компонент. */
final class RiverArcTest {
    @Test
    void indexedQueueMatchesIndependentBellmanFordAcrossCyclesAndComponents() {
        var geometry = RiverCases.geometry(RiverCases.mixed().build());
        int chords = 0;
        for (int i = 0; i < geometry.sectionSlots(); i++) {
            var section = geometry.section(i);
            if (section != null) {
                chords += section.chords();
            }
        }
        var graph = new RiverArcGraph(geometry, chords);
        var actual = RiverArcDistances.from(graph);
        var reference = new double[graph.size()];
        Arrays.fill(reference, Double.POSITIVE_INFINITY);
        for (int i = 0; i < reference.length; i++) {
            if (!Double.isFinite(reference[i])) {
                reference[i] = 0;
                relax(graph, reference);
            }
        }
        for (int i = 0; i < reference.length; i++) {
            assertEquals(reference[i], actual[i], 1e-9);
        }
    }

    private static void relax(RiverArcGraph graph, double[] values) {
        boolean changed = true;
        for (int pass = 0; changed && pass < graph.size(); pass++) {
            changed = false;
            for (int i = 0; i < graph.size(); i++) {
                for (int j = graph.first(i); j < graph.end(i); j++) {
                    int next = graph.neighbor(j);
                    double cost = values[i] + graph.length(i, next);
                    if (cost < values[next]) {
                        values[next] = cost;
                        changed = true;
                    }
                }
            }
        }
    }

    @Test
    void straightComponentRetainsTravelAndUnitCanonicalTangent() {
        var b = new WorldMapBuilder(64);
        for (int x = 5; x < 25; x++) {
            RiverCases.river(b, 10, x);
        }
        var p = new RiverPerspective(RiverCases.geometry(b.build()));
        double last = p.sample(10 * 36 + 18, 5 * 36 + 18).travel();
        for (int x = 6; x < 25; x++) {
            var c = new Cell(10, x);
            var point = p.sample(c.x() * 36 + 18, c.y() * 36 + 18);
            assertTrue(point.travel() > last);
            assertEquals(1, Math.hypot(point.tangentX(), point.tangentY()), 1e-12);
            assertTrue(point.tangentX() >= 0);
            last = point.travel();
        }
    }
}
