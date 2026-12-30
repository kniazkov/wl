package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

/** Региональные владельцы. Суммирование соседей никогда не зависит от порядка растеризации. */
final class SwampNeighborhood {
    // 49 px силы; край депрессии: 9+1.15*13.8+23+2.9 < 52 px
    // от центра владельца. Два целых соседних столбца и строки достаточны.
    private static final int HALO = 2;
    private final int left;
    private final int top;
    private final int columns;
    private final List<List<SwampPatch>> entries;

    SwampNeighborhood(ShorePlan plan, List<SwampPatch> patches) {
        left = Math.floorDiv(plan.left(), 36);
        top = Math.floorDiv(plan.top(), 36);
        columns = Math.floorDiv(plan.right() - 1, 36) - left + 1;
        int rows = Math.floorDiv(plan.bottom() - 1, 36) - top + 1;
        var result = new ArrayList<List<SwampPatch>>(columns * rows);
        for (int i = 0; i < columns * rows; i++) {
            checkpoint();
            int x = left + i % columns;
            int y = top + i / columns;
            // Сохраняем заданный порядок: row-major для мира, порядок marshCells для oracle.
            result.add(patches.stream().filter(p -> Math.abs(x - p.column()) <= HALO
                    && Math.abs(y - p.row()) <= HALO).toList());
        }
        entries = List.copyOf(result);
    }

    List<SwampPatch> at(int x, int y) {
        return entries.get((Math.floorDiv(y, 36) - top) * columns + Math.floorDiv(x, 36) - left);
    }

    static List<SwampPatch> patches(LandscapeGeometry geography, ShorePlan plan) {
        long fingerprint = geography.fingerprint();
        var result = new ArrayList<SwampPatch>();
        int left = Math.max(0, Math.floorDiv(plan.left(), 36) - HALO);
        int top = Math.max(0, Math.floorDiv(plan.top(), 36) - HALO);
        int right = Math.min(geography.size() - 1, Math.floorDiv(plan.right() - 1, 36) + HALO);
        int bottom = Math.min(geography.size() - 1, Math.floorDiv(plan.bottom() - 1, 36) + HALO);
        for (int y = top; y <= bottom; y++) {
            checkpoint();
            for (int x = left; x <= right; x++) {
                if (geography.terrain(new Cell(x, y)) == Terrain.SWAMP) {
                    // У владельца собственный поток: соседние блоки получают ту же впадину.
                    long seed = fingerprint ^ (long) x * 0x9e3779b9L ^ (long) y * 0x85ebca6bL;
                    result.add(SwampPatch.generate(x, y, new SwampRandom((int) (seed ^ (seed >>> 32)))));
                }
            }
        }
        return List.copyOf(result);
    }

    static boolean near(LandscapeGeometry geography, ShorePlan plan) {
        int left = Math.max(0, Math.floorDiv(plan.left(), 36) - HALO);
        int top = Math.max(0, Math.floorDiv(plan.top(), 36) - HALO);
        int right = Math.min(geography.size() - 1, Math.floorDiv(plan.right() - 1, 36) + HALO);
        int bottom = Math.min(geography.size() - 1, Math.floorDiv(plan.bottom() - 1, 36) + HALO);
        for (int y = top; y <= bottom; y++) {
            checkpoint();
            for (int x = left; x <= right; x++) {
                if (geography.terrain(new Cell(x, y)) == Terrain.SWAMP) {
                    return true;
                }
            }
        }
        return false;
    }

    static long bytes(ShorePlan plan) {
        // На владельца не более четырёх впадин по пять double; на клетку
        // выборки не более 25 ссылок. Запас также учитывает обе таблицы ссылок.
        long columns = Math.ceilDiv(plan.width(), 36) + 6L;
        long rows = Math.ceilDiv(plan.height(), 36) + 6L;
        return columns * rows * 512;
    }

    static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Подготовка болота отменена");
        }
    }
}
