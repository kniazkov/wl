package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.RecruitmentView;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Optional;

/** Преобразования основной карты и рамки миникарты в общих координатах. */
final class Camera {
    static final int TILE = 36;
    static final int MINI = 256;
    private final int size;
    private Cell center;
    private Cell returnTo;
    private int width;
    private int height;

    Camera(int size, Cell center) {
        this.size = size;
        this.center = center;
    }

    void fit(int w, int h) {
        width = w;
        height = h;
        move(center);
    }

    void move(Cell cell) {
        center = new Cell(axis(cell.x(), width), axis(cell.y(), height));
    }

    private int axis(int point, int length) {
        if (length >= size * TILE) {
            return size / 2;
        }
        int low = (length - 1) / (2 * TILE);
        return Math.clamp(point, low, size - 1 - low);
    }

    void pan(int dx, int dy) {
        move(new Cell(center.x() + dx, center.y() + dy));
    }

    void navigate(int x, int y) {
        move(new Cell(Math.floorDiv(x * size, MINI), Math.floorDiv(y * size, MINI)));
    }

    private int offset(int location, int length) {
        int extra = length - size * TILE;
        return extra > 0 ? extra / 2 : Math.clamp(length / 2 - location * TILE - TILE / 2, extra, 0);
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
        return offset(center.x(), width);
    }

    int top() {
        return offset(center.y(), height);
    }

    Optional<Cell> cell(Point p) {
        int x = Math.floorDiv(p.x - left(), TILE);
        int y = Math.floorDiv(p.y - top(), TILE);
        if (x < 0 || x >= size || y < 0 || y >= size || p.x >= width || p.y >= height) {
            return Optional.empty();
        }
        return Optional.of(new Cell(x, y));
    }

    Rectangle viewport() {
        return new Rectangle(first(left()), first(top()), span(width), span(height));
    }

    private int first(int offset) {
        return Math.max(0, Math.round(-offset * (float) MINI / (size * TILE)));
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
