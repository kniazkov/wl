package com.kniazkov.war.ui.map.vector.contour;

import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContourKernelTest {
    @Test
    void explicitExteriorWeightChangesOnlyExpectedBoundaryInterpolation() {
        var region = new ContourRegion(100, -201, 3, 3);
        ContourSample sample = (x, y) -> {
            // Внешний отсчёт задаётся рамкой, а не читается из чужого поля.
            assertEquals(101, x);
            assertEquals(-200, y);
            return 11;
        };
        var neutral = Contour.trace(new ContourGrid(region, sample, 1, 1, 0));
        var rock = Contour.trace(new ContourGrid(region, sample, 1, 1, -50));
        assertEquals(4, neutral.edges());
        assertEquals(4, rock.edges());
        assertEquals(1, rock.rings());
        assertEquals(1, neutral.rings());
        assertEquals(List.of("M1010,-2009", "L1001,-2000", "L1010,-1991", "L1019,-2000", "Z"),
                path(neutral));
        assertEquals(List.of("M1010,-2002", "L1008,-2000", "L1010,-1998", "L1012,-2000", "Z"),
                path(rock));
    }

    @Test
    void signedDirectionNegativeThresholdAndEqualityHaveExactTopology() {
        var region = new ContourRegion(-22, 37, 3, 3);
        var positive = Contour.trace(new ContourGrid(region, (x, y) -> 20, 1, 1, -50));
        var negative = Contour.trace(new ContourGrid(region, (x, y) -> -20, -1, 1, 50));
        assertEquals(path(positive), path(negative));
        var negativeLevel = Contour.trace(new ContourGrid(region, (x, y) -> 0, 1, -1, -2));
        assertEquals(4, negativeLevel.edges());
        assertEquals(1, negativeLevel.rings());
        var equal = Contour.trace(new ContourGrid(region, (x, y) -> -1, 1, -1, -2));
        assertEquals(0, equal.edges());
        assertEquals(0, equal.rings());
        assertTrue(path(equal).isEmpty());
    }

    @Test
    void saddleAndHoleUseCanonicalClosedEvenOddRingsWithoutSharedPath() {
        var region = new ContourRegion(0, 0, 9, 9);
        ContourSample ring = (x, y) -> x >= 2 && x <= 6 && y >= 2 && y <= 6
                && !(x >= 3 && x <= 5 && y >= 3 && y <= 5) ? 1 : -1;
        var grid = new ContourGrid(region, ring, 1, .5, -1);
        var first = Contour.trace(grid);
        var second = Contour.trace(grid);
        assertEquals(2, first.rings());
        assertEquals(path(first), path(second));
        assertEquals(PathIterator.WIND_EVEN_ODD, first.path().getWindingRule());
        assertTrue(first.path().contains(2, 2));
        assertFalse(first.path().contains(4, 4));
        first.path().reset();
        assertFalse(path(second).isEmpty());

        var saddle = new ContourRegion(0, 0, 4, 4);
        var split = new ContourGrid(saddle, (x, y) -> x == y ? .3 : -.4, 1, .1, 0);
        var joined = new ContourGrid(saddle, (x, y) -> x == y ? .7 : -.1, 1, .1, 0);
        assertEquals(15, split.crossings(1, 1));
        assertEquals(3, split.paired(1, 1, 0));
        assertEquals(1, joined.paired(1, 1, 0));
        assertEquals(2, Contour.trace(split).rings());
        assertEquals(1, Contour.trace(joined).rings());
    }

    @Test
    void checkerboardBoundCancellationAndInvalidRequests() {
        int side = ContourRegion.MAX_SIDE;
        var maximum = new ContourRegion(0, 0, side, side);
        long nodes = (long) side * side;
        long edges = 2 * nodes - 2L * side;
        assertEquals(9L * (edges + edges / 2) + 8L * ((2 * nodes + 63) / 64),
                Contour.scratchBytes(maximum));
        var region = new ContourRegion(0, 0, 64, 64);
        var grid = new ContourGrid(region, (x, y) -> (x + y) % 2 == 0 ? 1 : -1, 1, 0, -50);
        var result = Contour.trace(grid);
        assertTrue(result.edges() + result.rings() <= Contour.capacity(result.edges()));
        assertEquals(result.edges() + result.rings(), path(result).size());
        assertThrows(IllegalArgumentException.class, () -> new ContourRegion(0, 0, side + 1, 1));
        assertThrows(ArithmeticException.class, () -> new ContourRegion(Integer.MAX_VALUE, 0, 2, 2));
        assertThrows(IllegalArgumentException.class, () -> new ContourGrid(region, (x, y) -> 0, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new ContourGrid(region, (x, y) -> 0, 1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> Contour.capacity(-1));
        var reads = new AtomicInteger();
        var cancelling = new ContourGrid(region, (x, y) -> {
            if (reads.incrementAndGet() == 100) {
                Thread.currentThread().interrupt();
            }
            return 1;
        }, 1, .5, 0);
        try {
            assertThrows(CancellationException.class, () -> Contour.trace(cancelling));
            assertTrue(reads.get() >= 100);
        } finally {
            Thread.interrupted();
        }
    }

    private static List<String> path(Contour.Result result) {
        var items = new ArrayList<String>();
        var iterator = result.path().getPathIterator(null);
        var values = new double[6];
        while (!iterator.isDone()) {
            int kind = iterator.currentSegment(values);
            if (kind == PathIterator.SEG_CLOSE) {
                items.add("Z");
            } else {
                String code = kind == PathIterator.SEG_MOVETO ? "M" : "L";
                items.add(code + Math.round(values[0] * 10) + "," + Math.round(values[1] * 10));
            }
            iterator.next();
        }
        return items;
    }
}
