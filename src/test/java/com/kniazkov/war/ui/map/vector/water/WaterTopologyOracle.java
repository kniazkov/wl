package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимый перебор общих сторон и объединение пар клеток, без производственного индекса. */
final class WaterTopologyOracle {
    private static final Comparator<WaterInterface> ORDER = Comparator
            .comparing(WaterInterface::water, Cell.ROW_ORDER).thenComparing(WaterInterface::side);

    private WaterTopologyOracle() {
    }

    static List<WaterInterface> edges(WorldMap map) {
        var result = new ArrayList<WaterInterface>();
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                var cell = new Cell(x, y);
                if (x > 0) {
                    add(map, result, new Cell(x - 1, y), cell, WaterSide.EAST, WaterSide.WEST);
                }
                if (y > 0) {
                    add(map, result, new Cell(x, y - 1), cell, WaterSide.SOUTH, WaterSide.NORTH);
                }
            }
        }
        return result.stream().sorted(ORDER).toList();
    }

    private static void add(WorldMap map, List<WaterInterface> result, Cell a, Cell b,
                            WaterSide forward, WaterSide back) {
        Terrain first = map.terrain(a);
        Terrain second = map.terrain(b);
        if (first == Terrain.WATER && second != Terrain.WATER) {
            result.add(new WaterInterface(a, forward, second));
        } else if (second == Terrain.WATER && first != Terrain.WATER) {
            result.add(new WaterInterface(b, back, first));
        }
    }

    static void checkContours(WorldMap map, WaterTopology actual, List<WaterInterface> expected) {
        var seen = new HashSet<WaterInterface>();
        boolean closedSeen = false;
        WaterInterface lastStart = null;
        int count = 0;
        for (var contour : actual.contours()) {
            var interfaces = contour.interfaces();
            assertEquals(contour.count(), interfaces.size());
            var start = interfaces.getFirst();
            if (contour.closed() && !closedSeen) {
                lastStart = null;
            }
            if (lastStart != null) {
                assertTrue(ORDER.compare(lastStart, start) < 0);
            }
            lastStart = start;
            if (contour.closed()) {
                closedSeen = true;
                assertEquals(start.from(), interfaces.getLast().to());
                assertEquals(start, interfaces.stream().min(ORDER).orElseThrow());
            } else {
                assertFalse(closedSeen, "Открытые цепи идут раньше циклов");
                assertTrue(perimeter(map, start.from()));
                assertTrue(perimeter(map, interfaces.getLast().to()));
            }
            checkChain(map, actual, interfaces, seen);
            count += interfaces.size();
        }
        assertEquals(expected.size(), count);
        assertEquals(new HashSet<>(expected), seen);
    }

    private static void checkChain(WorldMap map, WaterTopology actual, List<WaterInterface> interfaces,
                                   HashSet<WaterInterface> seen) {
        WaterInterface previous = null;
        var body = actual.body(interfaces.getFirst().water()).orElseThrow();
        for (var edge : interfaces) {
            assertTrue(seen.add(edge), "Повтор стороны " + edge);
            assertEquals(body, actual.body(edge.water()).orElseThrow());
            if (previous != null) {
                assertEquals(previous.to(), edge.from());
            }
            assertDirection(map, edge);
            previous = edge;
        }
    }

    private static void assertDirection(WorldMap map, WaterInterface edge) {
        var a = edge.from();
        var b = edge.to();
        assertEquals(1, Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()));
        double cross = (b.x() - a.x()) * (edge.water().y() + .5 - a.y())
                - (b.y() - a.y()) * (edge.water().x() + .5 - a.x());
        assertEquals(.5, cross, "В экранных координатах вода справа от ориентированного ребра");
        assertEquals(Terrain.WATER, map.terrain(edge.water()));
        assertEquals(edge.neighbor(), map.terrain(edge.other()));
    }

    private static boolean perimeter(WorldMap map, Cell point) {
        return point.x() == 0 || point.y() == 0 || point.x() == map.size() || point.y() == map.size();
    }

    static void checkBodies(WorldMap map, WaterTopology actual) {
        int size = map.size();
        int[] parents = new int[size * size];
        Arrays.setAll(parents, i -> map.terrain(new Cell(i % size, i / size)) == Terrain.WATER ? i : -1);
        joinNeighbors(parents, size);
        int[] counts = new int[parents.length];
        boolean[] boundary = new boolean[parents.length];
        for (int i = 0; i < parents.length; i++) {
            if (parents[i] >= 0) {
                int root = root(parents, i);
                counts[root]++;
                boundary[root] |= i < size || i >= parents.length - size || i % size == 0 || i % size == size - 1;
            }
        }
        var bodies = new ArrayList<WaterBody>();
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] != 0) {
                bodies.add(new WaterBody(new Cell(i % size, i / size), counts[i], boundary[i]));
            }
        }
        assertEquals(bodies, actual.bodies());
        checkMembers(actual, size, parents, counts, boundary);
    }

    private static void joinNeighbors(int[] parents, int size) {
        for (int i = 0; i < parents.length; i++) {
            if (parents[i] >= 0) {
                if (i % size != 0 && parents[i - 1] >= 0) {
                    join(parents, i, i - 1);
                }
                if (i >= size && parents[i - size] >= 0) {
                    join(parents, i, i - size);
                }
            }
        }
    }

    private static void checkMembers(WaterTopology actual, int size, int[] parents, int[] counts, boolean[] boundary) {
        for (int i = 0; i < parents.length; i++) {
            var body = actual.body(new Cell(i % size, i / size));
            if (parents[i] < 0) {
                assertTrue(body.isEmpty());
            } else {
                int id = root(parents, i);
                assertEquals(new WaterBody(new Cell(id % size, id / size), counts[id], boundary[id]),
                        body.orElseThrow());
            }
        }
    }

    private static void join(int[] parents, int a, int b) {
        int x = root(parents, a);
        int y = root(parents, b);
        parents[Math.max(x, y)] = Math.min(x, y);
    }

    private static int root(int[] parents, int id) {
        int current = id;
        while (parents[current] != current) {
            current = parents[current];
        }
        parents[id] = current;
        return current;
    }

    static List<WaterInterface> region(List<WaterInterface> all, WorldBounds area) {
        if (area.empty()) {
            return List.of();
        }
        return all.stream().filter(edge -> segmentTouches(edge, area)).toList();
    }

    private static boolean segmentTouches(WaterInterface edge, WorldBounds area) {
        var a = edge.from();
        var b = edge.to();
        if (a.x() == b.x()) {
            return area.left() <= a.x() && a.x() <= area.right()
                    && crosses(a.y(), b.y(), area.top(), area.bottom());
        }
        return area.top() <= a.y() && a.y() <= area.bottom()
                && crosses(a.x(), b.x(), area.left(), area.right());
    }

    private static boolean crosses(int a, int b, double start, double end) {
        return !(Math.max(a, b) < start || Math.min(a, b) > end);
    }
}
