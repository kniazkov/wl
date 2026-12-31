package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.ui.map.vector.RasterSource;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;
import java.util.Objects;

/** Новый фон партии; классический художник остаётся только временной подложкой. */
final class RasterMapBackground implements MapBackground {
    private final ClassicBackground classic;
    private final RasterSource source;
    private RasterDisplay display;
    private Runnable repaint = () -> { };
    private boolean ownDisplay;
    private boolean closed;

    RasterMapBackground(WorldMap map, List<RoadSegment> roads) {
        classic = new ClassicBackground(map, roads);
        source = new RasterSource(map.size(), variant -> ClassicScene.prepare(classic));
    }

    void repaintWith(Runnable action) {
        repaint = Objects.requireNonNull(action, "repaint");
    }

    void use(RasterDisplay attached) {
        Objects.requireNonNull(attached, "display");
        if (closed) {
            throw new IllegalStateException("Фон закрытой партии");
        }
        if (display != attached) {
            detach();
            display = attached;
            ownDisplay = false;
            display.show(source, classic);
        }
    }

    @Override
    public void draw(Graphics2D pen, Rectangle visible) {
        if (closed) {
            // Запоздалый repaint закрытой страницы не запускает новые работы.
            return;
        }
        if (display == null) {
            // Для самостоятельной страницы исполнитель создаётся только при показе.
            // Обычное окно заранее передаёт один общий RasterDisplay.
            display = new RasterDisplay(() -> repaint.run());
            ownDisplay = true;
            display.show(source, classic);
        }
        display.draw(pen, visible);
    }

    void close() {
        closed = true;
        detach();
        repaint = () -> { };
    }

    private void detach() {
        if (display != null) {
            if (ownDisplay) {
                display.close();
            } else {
                display.hide(source);
            }
            display = null;
        }
    }
}
