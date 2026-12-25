package com.kniazkov.war.ui.desk;

import java.awt.Point;

/** Захват одной области левой кнопкой. Сохраняется между перерисовками до отпускания или сброса. */
final class Press {
    private static final int THRESHOLD = 4;
    private final Sheet.Zone zone;
    private final boolean movable;
    private Point last;
    private boolean moved;

    Press(Sheet.Zone zone, Point origin) {
        this.zone = zone;
        movable = zone.pan() != null && zone.pan().allowed().test(origin);
        last = origin;
    }

    boolean panning() {
        return moved && movable;
    }

    void drag(Point point) {
        if (zone.drag() != null) {
            zone.drag().accept(point);
        } else if (zone.pan() != null) {
            slide(point);
        }
    }

    private void slide(Point point) {
        if (!moved && last.distanceSq(point) < THRESHOLD * THRESHOLD) {
            return;
        }
        // Даже у края карты или при захвате занятой клетки жест больше не считается щелчком.
        moved = true;
        if (movable && !last.equals(point)) {
            zone.pan().shift().accept(point.x - last.x, point.y - last.y);
        }
        last = point;
    }

    void release(Point point) {
        if (zone.pan() != null) {
            slide(point);
        }
        if (moved || !zone.area().contains(point)) {
            return;
        }
        if (zone.click() != null) {
            zone.click().run();
        } else if (zone.tap() != null) {
            zone.tap().accept(point);
        }
    }
}
