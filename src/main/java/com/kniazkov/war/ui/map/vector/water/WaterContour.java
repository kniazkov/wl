package com.kniazkov.war.ui.map.vector.water;

import java.util.Arrays;
import java.util.List;

/** Каноническая цепь ориентированных общих сторон, включая явно отмеченные устья. */
public final class WaterContour {
    private final WaterFaces faces;
    private final int[] ids;
    private final boolean closed;

    WaterContour(WaterFaces faces, int[] path, int length, boolean closed) {
        this.faces = faces;
        // Временный массив построителя сразу переиспользуется следующей цепью.
        ids = Arrays.copyOf(path, length);
        this.closed = closed;
    }

    /** {@return замкнута ли цепь либо заканчивается на краю мира} */
    public boolean closed() {
        return closed;
    }

    /** {@return число ориентированных общих сторон} */
    public int count() {
        return ids.length;
    }

    /**
     * Восстанавливает в каноническом порядке полные сведения о рёбрах.
     * Записи не удерживаются в индексе; там хранятся только целые номера.
     * @return неизменяемый список общих сторон
     */
    public List<WaterInterface> interfaces() {
        return Arrays.stream(ids).mapToObj(faces::edge).toList();
    }
}
