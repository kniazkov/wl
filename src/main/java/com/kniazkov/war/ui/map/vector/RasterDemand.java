package com.kniazkov.war.ui.map.vector;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Неизменяемый спрос кадра: видимая область прежде окружения, порядок внутри задаёт клиент.
 * @param visible видимые блоки
 * @param neighbors соседние блоки для упреждающей подготовки
 */
public record RasterDemand(List<BlockPosition> visible, List<BlockPosition> neighbors) {
    /** Пустое поле видимости. */
    public static final RasterDemand EMPTY = new RasterDemand(List.of(), List.of());

    /** Устраняет повторения, включая соседа, уже видимого на экране. */
    public RasterDemand {
        visible = List.copyOf(new LinkedHashSet<>(visible));
        var unique = new LinkedHashSet<>(neighbors);
        unique.removeAll(visible);
        neighbors = List.copyOf(unique);
    }

    List<BlockPosition> ordered() {
        var ordered = new ArrayList<>(visible);
        ordered.addAll(neighbors);
        return ordered;
    }

    boolean contains(BlockPosition position) {
        return visible.contains(position) || neighbors.contains(position);
    }

    void validate(int size) {
        int count = (size + BlockRasterizer.BLOCK_CELLS - 1) / BlockRasterizer.BLOCK_CELLS;
        for (var position : ordered()) {
            Objects.requireNonNull(position, "position");
            if (position.column() >= count || position.row() >= count) {
                throw new IllegalArgumentException("Спрос на блок вне текущей карты");
            }
        }
    }
}
