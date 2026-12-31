package com.kniazkov.war.ui.map.vector.swamp;

import java.awt.BasicStroke;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Доказательные крайние размеры и правило локального разрешения конфликтов. */
final class SwampTuftBoundsTest {
    @Test
    void allControlPointsAndStrokeFitConservativeTwentyFourPixelFootprint() {
        for (int seed = 0; seed < 1000; seed++) {
            for (int heads = 0; heads <= 4; heads++) {
                var root = new SwampTuft(144.03, 144.07, 1.12, heads, 0);
                var layers = new SwampTuftGeometry(root, new SwampRandom(seed * 137_631)).build();
                Stream.concat(layers.shadows().stream(), layers.plants().stream()).forEach(shape -> {
                    var geometry = shape.width() == 0 ? shape.path() : new BasicStroke(shape.width(),
                            BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER).createStrokedShape(shape.path());
                    var box = geometry.getBounds2D();
                    assertTrue(box.getMinX() > root.x() - 24);
                    assertTrue(box.getMaxX() < root.x() + 24);
                    assertTrue(box.getMinY() > root.y() - 24);
                    assertTrue(box.getMaxY() < root.y() + 24);
                });
                assertEquals(2, layers.shadows().size());
                assertEquals(16 + 5 * heads, layers.plants().size());
            }
        }
    }

    @Test
    void rejectedHigherPriorityNeighborStillBlocksAndNoGreedyChainIsNeeded() {
        var high = new SwampTuft(100, 100, 1, 2, 1);
        var middle = new SwampTuft(104, 100, 1, 2, 2);
        var low = new SwampTuft(108, 100, 1, 2, 3);
        var all = List.of(low, middle, high);
        var selection = new SwampTuftSelection();
        all.forEach(selection::add);
        assertEquals(List.of(high), selection.select(all));
        // Удалённый более высокий приоритет не изменяет решение low:
        // непобедивший middle всё равно перекрывает его.
        var local = new SwampTuftSelection();
        List.of(low, middle).forEach(local::add);
        assertEquals(List.of(middle), local.select(List.of(low, middle)));
    }
}
