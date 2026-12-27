package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterSource;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/**
 * Один растровый исполнитель окна, общий для последовательно открываемых партий.
 * Устаревшие работники остаются в пределах того же бюджета до фактического выхода.
 */
public final class RasterDisplay implements AutoCloseable {
    private final SwingRasterBackground background;
    private RasterSource source;

    /**
     * Создаёт исполнитель без построения карты.
     * @param repaint запрос перерисовки окна, не сбрасывающий текущий ввод
     */
    public RasterDisplay(Runnable repaint) {
        background = new SwingRasterBackground(RasterCache.DEFAULT_BUDGET, repaint);
    }

    void show(RasterSource next, MapBackground classic) {
        background.show(next, "comparison", classic);
        source = next;
    }

    void hide(RasterSource previous) {
        if (source == previous) {
            source = null;
            background.clear();
        }
    }

    void draw(Graphics2D pen, Rectangle visible) {
        background.draw(pen, visible);
    }

    long usedBytes() {
        return background.usedBytes();
    }

    long reservedBytes() {
        return background.reservedBytes();
    }

    int activeCount() {
        return background.activeCount();
    }

    boolean terminated() {
        return background.terminated();
    }

    /** Закрывает исполнитель всего окна, не ожидая фоновых вычислений в EDT. */
    @Override
    public void close() {
        source = null;
        background.close();
    }
}
