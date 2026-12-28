package com.kniazkov.war.ui.map.vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Пространственный индекс полных областей. Длинная фигура не размножается по всему миру. */
final class FigureIndex {
    private static final int BLOCK = 16;
    private static final int MAX_BUCKETS = 16;
    private final List<VectorFigure> figures;
    private final Map<Bucket, List<Integer>> buckets;
    private final List<Integer> wide;

    FigureIndex(int size, List<VectorFigure> figures) {
        this.figures = figures;
        var local = new HashMap<Bucket, List<Integer>>();
        var large = new ArrayList<Integer>();
        for (int index = 0; index < figures.size(); index++) {
            var bounds = figures.get(index).bounds();
            if (!within(bounds, size) || !put(local, bounds, index)) {
                large.add(index);
            }
        }
        local.replaceAll((bucket, entries) -> List.copyOf(entries));
        buckets = Map.copyOf(local);
        wide = List.copyOf(large);
    }

    private static boolean within(WorldBounds bounds, int size) {
        return bounds.left() >= 0 && bounds.top() >= 0 && bounds.right() <= size && bounds.bottom() <= size;
    }

    private static boolean put(Map<Bucket, List<Integer>> local, WorldBounds bounds, int index) {
        // Правая и нижняя границы исключены; фигура, заканчивающаяся на стыке,
        // не занимала соседний блок. Для выступающего контура индексируем оба.
        int x0 = (int) Math.floor(bounds.left() / BLOCK);
        int y0 = (int) Math.floor(bounds.top() / BLOCK);
        int x1 = ((int) Math.ceil(bounds.right()) - 1) / BLOCK;
        int y1 = ((int) Math.ceil(bounds.bottom()) - 1) / BLOCK;
        if ((x1 - x0 + 1) * (y1 - y0 + 1) > MAX_BUCKETS) {
            return false;
        }
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                local.computeIfAbsent(new Bucket(x, y), ignored -> new ArrayList<>()).add(index);
            }
        }
        return true;
    }

    List<VectorFigure> query(WorldBounds area) {
        if (area.empty()) {
            return List.of();
        }
        // Память временной выборки зависит от найденных записей, не от площади мира.
        var selected = new TreeSet<Integer>();
        for (int index : wide) {
            if (figures.get(index).bounds().intersects(area)) {
                selected.add(index);
            }
        }
        buckets.forEach((bucket, entries) -> {
            if (bucket.intersects(area)) {
                selected.addAll(entries);
            }
        });
        return selected.stream().map(figures::get).filter(figure -> figure.bounds().intersects(area)).toList();
    }

    boolean contains(WorldBounds area, FigureLayer layer) {
        if (area.empty()) {
            return false;
        }
        if (contains(wide, area, layer)) {
            return true;
        }
        for (var entry : buckets.entrySet()) {
            if (entry.getKey().intersects(area) && contains(entry.getValue(), area, layer)) {
                return true;
            }
        }
        return false;
    }

    private boolean contains(List<Integer> entries, WorldBounds area, FigureLayer layer) {
        for (int index : entries) {
            var figure = figures.get(index);
            if (figure.layer() == layer && figure.bounds().intersects(area)) {
                return true;
            }
        }
        return false;
    }

    long memberships() {
        return wide.size() + buckets.values().stream().mapToLong(List::size).sum();
    }

    private record Bucket(int x, int y) {
        boolean intersects(WorldBounds area) {
            return x * BLOCK < area.right() && (x + 1) * BLOCK > area.left()
                    && y * BLOCK < area.bottom() && (y + 1) * BLOCK > area.top();
        }
    }
}
