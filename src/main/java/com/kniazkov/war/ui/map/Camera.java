package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.RecruitmentView;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Optional;

/** Преобразования основной карты и рамки миникарты в общих координатах. */
final class Camera {
    static final int TILE = RasterScale.CELL_PIXELS;
    static final int MINI = 256;
    private final int size;
    private int centerX;
    private int centerY;
    private Cell returnTo;
    private int width;
    private int height;

    Camera(int size, Cell center) {
        this.size = size;
        move(center);
    }

    void fit(int w, int h) {
        width = w;
        height = h;
        focus(centerX, centerY);
    }

    void move(Cell cell) {
        focus(cell.x() * TILE + TILE / 2, cell.y() * TILE + TILE / 2);
    }

    private void focus(int x, int y) {
        centerX = axis(x, width);
        centerY = axis(y, height);
    }

    private int axis(int point, int length) {
        int extent = size * TILE;
        if (length >= extent) {
            return extent / 2;
        }
        int half = length / 2;
        return Math.clamp(point, half, extent - length + half);
    }

    void pan(int dx, int dy) {
        focus(centerX + dx * TILE, centerY + dy * TILE);
    }

    void drag(int dx, int dy) {
        focus(centerX - dx, centerY - dy);
    }

    void navigate(int x, int y) {
        move(new Cell(Math.floorDiv(x * size, MINI), Math.floorDiv(y * size, MINI)));
    }

    private int offset(int location, int length) {
        int extra = length - size * TILE;
        return extra > 0 ? extra / 2 : length / 2 - location;
    }

    void transition(PlayerPosition previous, PlayerPosition next) {
        var home = next.inspection().startingCastle();
        if (previous.round() != next.round() || !previous.inspection().startingCastle().equals(home)) {
            returnTo = home.orElse(null);
        }
        if (next.pendingDecision().orElse(null) instanceof RecruitmentView.Arrivals hired) {
            returnTo = hired.castle();
        }
        if (next.canIssueOrders()) {
            if (returnTo != null) {
                move(returnTo);
                returnTo = null;
            } else if (!previous.canIssueOrders() && previous.pendingDecision().isEmpty()) {
                home.ifPresent(this::move);
            }
        }
    }

    int beside(Cell site, int panelHeight) {
        int y = top() + site.y() * TILE;
        int above = y - panelHeight - 14;
        return above >= 48 ? above : y + TILE * 2 + 14;
    }

    int height() {
        return height;
    }

    int left() {
        return offset(centerX, width);
    }

    int top() {
        return offset(centerY, height);
    }

    Optional<Cell> cell(Point p) {
        if (p.x < 0 || p.y < 0 || p.x >= width || p.y >= height) {
            return Optional.empty();
        }
        int x = Math.floorDiv(p.x - left(), TILE);
        int y = Math.floorDiv(p.y - top(), TILE);
        if (x < 0 || x >= size || y < 0 || y >= size) {
            return Optional.empty();
        }
        return Optional.of(new Cell(x, y));
    }

    Rectangle viewport() {
        int w = span(width);
        int h = span(height);
        return new Rectangle(first(left(), w), first(top(), h), w, h);
    }

    private int first(int offset, int span) {
        return Math.clamp(Math.round(-offset * (float) MINI / (size * TILE)), 0, MINI - span);
    }

    private int span(int length) {
        return Math.min(MINI, Math.round(length * (float) MINI / (size * TILE)));
    }

    Rectangle visible() {
        int x = Math.max(0, -left() / TILE - 1);
        int y = Math.max(0, -top() / TILE - 1);
        return new Rectangle(x, y, Math.min(size - x, width / TILE + 4), Math.min(size - y, height / TILE + 4));
    }
}
