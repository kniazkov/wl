package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.map.vector.RasterSource;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;
import java.util.Objects;

/** Два независимых пути фона одной неизменяемой карты; игровые слои остаются в Landscape. */
final class ComparisonBackground implements MapBackground {
    private final ClassicBackground classic;
    private final RasterSource source;
    private RasterDisplay display;
    private Runnable repaint = () -> { };
    private boolean ownDisplay;
    private boolean vector;

    ComparisonBackground(WorldMap map, List<RoadSegment> roads) {
        classic = new ClassicBackground(map, roads);
        source = new RasterSource(map.size(), variant -> ClassicScene.prepare(classic));
    }

    void repaintWith(Runnable action) {
        repaint = Objects.requireNonNull(action, "repaint");
    }

    void use(RasterDisplay attached) {
        Objects.requireNonNull(attached, "display");
        if (display != attached) {
            detach();
            display = attached;
            ownDisplay = false;
            if (vector) {
                display.show(source, classic);
            }
        }
    }

    void button(Sheet sheet, int x) {
        sheet.button(new Rectangle(x, 366, Camera.MINI, 24),
                sheet.text(vector ? "background.vector" : "background.classic"), Sheet.Style.of(vector), this::toggle);
    }

    void toggle() {
        vector = !vector;
        if (vector) {
            if (display == null) {
                display = new RasterDisplay(() -> repaint.run());
                ownDisplay = true;
            }
            display.show(source, classic);
        } else {
            display.hide(source);
        }
    }

    @Override
    public void draw(Graphics2D pen, Rectangle visible) {
        if (vector) {
            display.draw(pen, visible);
        } else {
            classic.draw(pen, visible);
        }
    }

    void close() {
        vector = false;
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
