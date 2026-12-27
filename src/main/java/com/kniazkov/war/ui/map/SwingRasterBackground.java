package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.RasterBlock;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RasterScheduler;
import com.kniazkov.war.ui.map.vector.RasterSource;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Objects;

/**
 * Адаптер фона одного представления: EDT передаёт спрос и рисует только готовое.
 * Хранит классический фон той же карты как резерв, не управляет игровыми отметками.
 */
final class SwingRasterBackground implements MapBackground, AutoCloseable {
    private final RasterScheduler scheduler;
    private final SwingRasterRepaint notifications;
    private RasterSource source;
    private String variant;
    private MapBackground fallback;
    private long generation;
    private boolean closed;

    SwingRasterBackground(long budget, Runnable repaint) {
        notifications = new SwingRasterRepaint(this::current, Objects.requireNonNull(repaint, "repaint"));
        scheduler = new RasterScheduler(budget, notifications::offer);
    }

    void show(RasterSource next, String style, MapBackground classic) {
        requireEdt();
        if (closed || Objects.requireNonNull(style, "style").isBlank()) {
            throw new IllegalStateException("Представление недоступно");
        }
        Objects.requireNonNull(next, "source");
        Objects.requireNonNull(classic, "classic");
        if (source != next || !style.equals(variant)) {
            clear();
            source = next;
            variant = style;
        }
        fallback = classic;
    }

    @Override
    public void draw(Graphics2D pen, Rectangle visible) {
        requireEdt();
        if (source == null) {
            return;
        }
        RasterScale scale;
        try {
            scale = RasterScale.from(pen);
        } catch (IllegalArgumentException unsupported) {
            // Неподдерживаемый трансформ не оставляет старых работ в другом масштабе.
            scheduler.clear();
            generation = 0;
            classic(pen, visible);
            return;
        }
        generation = scheduler.configure(source, variant, scale);
        var demand = VisibleBlocks.demand(source.size(), pen, visible, scale);
        scheduler.request(generation, demand);
        var ready = new ArrayList<RasterBlock>();
        for (var position : demand.visible()) {
            scheduler.find(generation, position).ifPresent(ready::add);
        }
        if (ready.size() != demand.visible().size()) {
            classic(pen, visible);
        }
        // Рисуем резерв первым: даже дробная камера и граница готового блока не открывают пустоту.
        ready.forEach(block -> block.draw(pen));
    }

    private void classic(Graphics2D pen, Rectangle visible) {
        var g = (Graphics2D) pen.create();
        try {
            fallback.draw(g, new Rectangle(visible));
        } finally {
            g.dispose();
        }
    }

    private boolean current(long id) {
        return id != 0 && id == generation && scheduler.current(id);
    }

    void clear() {
        requireEdt();
        generation = 0;
        source = null;
        variant = null;
        fallback = null;
        scheduler.clear();
    }

    @Override
    public void close() {
        requireEdt();
        if (!closed) {
            clear();
            closed = true;
            scheduler.close();
            notifications.close();
        }
    }

    private static void requireEdt() {
        if (!EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Фон управляется в EDT");
        }
    }

    int activeCount() {
        return scheduler.activeCount();
    }

    int pendingCount() {
        return scheduler.pendingCount();
    }

    long usedBytes() {
        return scheduler.usedBytes();
    }

    long reservedBytes() {
        return scheduler.reservedBytes();
    }

    boolean terminated() {
        return scheduler.terminated();
    }
}
