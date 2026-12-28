package com.kniazkov.war.ui.map.vector.contour;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.Objects;

/**
 * Канонические полосы общей логической решётки, а не локальных блоков.
 * Они закрывают фигуру за физическим ореолом, никогда на видимой границе.
 * @param region полная рабочая область материала
 */
public record ContourStripPlan(ContourRegion region) {
    static final int CORE = 256;
    // 9 физических пикселей при минимальном масштабе: даже после округления
    // границы и интерполяции в последней клетке остаётся не менее восьми.
    private static final int HALO = (int) Math.ceil(9 / RasterScale.MIN_RATIO);

    /** Проверяет принадлежность области допустимой общей решётке. */
    public ContourStripPlan {
        Objects.requireNonNull(region, "region");
    }

    /** {@return число полос, включая неполные на границах исходной области} */
    public int count() {
        int last = Math.max(region.top(), bottom() - (region.height() > 1 ? 1 : 0));
        return Math.floorDiv(last, CORE) - Math.floorDiv(region.top(), CORE) + 1;
    }

    int start(int index) {
        check(index);
        long line = ((long) Math.floorDiv(region.top(), CORE) + index) * CORE;
        return (int) Math.max(region.top(), line);
    }

    int end(int index) {
        check(index);
        long line = ((long) Math.floorDiv(region.top(), CORE) + index + 1) * CORE;
        return (int) Math.min(bottom(), line);
    }

    ContourRegion part(int index) {
        int top = (int) Math.max(region.top(), (long) start(index) - HALO);
        int end = (int) Math.min(bottom(), (long) end(index) + HALO);
        return new ContourRegion(region.left(), top, region.width(), end - top + 1);
    }

    private int bottom() {
        return region.top() + region.height() - 1;
    }

    private void check(int index) {
        if (index < 0 || index >= count()) {
            throw new IndexOutOfBoundsException("Полоса вне рабочей области");
        }
    }

    /**
     * Верхняя граница одного живого Path2D.Float и BitSet общей изолинии.
     * Поле материала принадлежит вызывающему коду и учитывается дополнительно.
     * @return рабочий резерв в байтах
     */
    public long scratchBytes() {
        long maximum = 0;
        for (int i = 0; i < count(); i++) {
            maximum = Math.max(maximum, Contour.scratchBytes(part(i)));
        }
        return maximum;
    }
}
