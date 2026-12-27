package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RoadLine;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Неизменяемые параметры скал и их локальный индекс, без поля высот и растров. */
public final class MountainTerrain {
    private final int size;
    private final LandscapeGeometry geometry;
    private final MountainRoads roads;
    private final List<MountainCone> cones;
    private final MountainIndex index;
    private final int peakCount;
    private final double maxHeight;

    /**
     * Подготавливает параметры один раз по исходному миру и существующим отрезкам дорог.
     * @param geometry неизменяемая география
     * @param source реальные отрезки общего художника
     */
    public MountainTerrain(LandscapeGeometry geometry, List<? extends RoadLine> source) {
        this.geometry = geometry;
        size = geometry.size();
        roads = new MountainRoads(geometry, source);
        var result = new ArrayList<MountainCone>();
        var peaks = new MountainPeak[size * size];
        peakCount = create(geometry, peaks, result);
        saddles(peaks, result);
        cones = List.copyOf(result);
        index = new MountainIndex(size, cones);
        maxHeight = cones.stream().mapToDouble(MountainCone::height).max().orElse(0);
    }

    private int create(LandscapeGeometry geometry, MountainPeak[] peaks, List<MountainCone> result) {
        int count = 0;
        for (int y = 0; y < size; y++) {
            MountainRandom.checkpoint();
            for (int x = 0; x < size; x++) {
                if (rock(geometry, x, y)) {
                    var cell = new Cell(x, y);
                    var random = new MountainRandom(cell, 0);
                    int neighbors = neighbors(geometry, x, y);
                    var peak = MountainPeak.create(cell, neighbors, rock(geometry, x, y - 1),
                            random, this::roadY);
                    peaks[y * size + x] = peak;
                    peak.append(random, result);
                    count++;
                }
            }
        }
        return count;
    }

    private double roadY(double x, double y) {
        return roads.nearest(x, y).map(MountainRoads.Nearest::y).orElse(Double.NaN);
    }

    private static boolean rock(LandscapeGeometry geometry, int x, int y) {
        var cell = new Cell(x, y);
        return geometry.contains(cell) && geometry.terrain(cell) == Terrain.MOUNTAINS;
    }

    private static int neighbors(LandscapeGeometry geometry, int x, int y) {
        return (rock(geometry, x + 1, y) ? 1 : 0) + (rock(geometry, x - 1, y) ? 1 : 0)
                + (rock(geometry, x, y - 1) ? 1 : 0) + (rock(geometry, x, y + 1) ? 1 : 0);
    }

    private void saddles(MountainPeak[] peaks, List<MountainCone> result) {
        for (int y = 0; y < size; y++) {
            MountainRandom.checkpoint();
            for (int x = 0; x < size; x++) {
                var peak = peaks[y * size + x];
                if (peak != null) {
                    var cell = new Cell(x, y);
                    if (x + 1 < size && peaks[y * size + x + 1] != null) {
                        result.add(peak.saddle(peaks[y * size + x + 1], new MountainRandom(cell, 1)));
                    }
                    if (y + 1 < size && peaks[(y + 1) * size + x] != null) {
                        result.add(peak.saddle(peaks[(y + 1) * size + x], new MountainRandom(cell, 2)));
                    }
                }
            }
        }
    }

    /** {@return размер исходного квадратного мира} */
    public int size() {
        return size;
    }

    LandscapeGeometry geometry() {
        return geometry;
    }

    MountainIndex index() {
        return index;
    }

    /** {@return все конусы: вершины с отрогами по строкам, затем рёбра east/south} */
    public List<MountainCone> cones() {
        return cones;
    }

    /** {@return число исходных горных клеток} */
    public int peakCount() {
        return peakCount;
    }

    /** {@return число уникальных седловин между кардинальными соседями} */
    public int saddleCount() {
        return cones.size() - 8 * peakCount;
    }

    /** {@return доказанный верх высоты объединения конусов до добавления фактуры} */
    public double maxHeight() {
        return maxHeight;
    }

    /** {@return неизменяемый локальный индекс фактической дороги} */
    public MountainRoads roads() {
        return roads;
    }

    /**
     * Передаёт номера всех возможных конусов в исходной клетке точки, в мировом порядке.
     * Это консервативная выборка; форма отдельного конуса проверяется на следующем этапе.
     * @param x абсцисса в логических пикселях
     * @param y ордината в логических пикселях
     * @param consumer получатель номера в cones()
     */
    public void candidates(double x, double y, IntConsumer consumer) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Неконечная координата скалы");
        }
        index.candidates(x, y, consumer);
    }

    /** {@return число ссылок в упакованном индексе} */
    public int indexedReferences() {
        return index.references();
    }

    /** {@return наибольшее число кандидатов одной клетки} */
    public int maxBucketSize() {
        return index.maximum();
    }

    /** {@return примитивная нагрузка без заголовков и ссылок JVM} */
    public long payloadBytes() {
        return 5L * Double.BYTES * cones.size() + index.bytes() + roads.payloadBytes();
    }
}
