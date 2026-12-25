package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.List;

import static com.kniazkov.war.ui.map.Camera.MINI;

/** Обзор неизменяемой позиции. При прокрутке меняется только рамка поверх готового изображения. */
final class Overview {
    enum Mode {
        OWNERS,
        WORK,
        ARMIES,
        SITES,
        OWN,
        BAGS
    }

    private Inspection view;
    private final int step;
    private final BufferedImage colorMap;
    private final BufferedImage grayMap;
    private final BufferedImage image = new BufferedImage(MINI, MINI, BufferedImage.TYPE_INT_RGB);
    private Mode mode;

    Overview(Inspection view, List<RoadSegment> roads) {
        this.view = view;
        step = MINI / view.map().size();
        colorMap = background(false, roads);
        grayMap = background(true, roads);
        select(Mode.OWNERS);
    }

    void sidebar(Sheet sheet, Camera camera, int x, boolean spectator) {
        draw(sheet.pen(), camera, x, 16);
        sheet.drag(new Rectangle(x, 16, MINI, MINI), p -> camera.navigate(p.x - x, p.y - 16));
        for (var mode : Overview.Mode.values()) {
            int left = x + mode.ordinal() % 2 * 131;
            int y = 282 + mode.ordinal() / 2 * 36;
            String label = spectator && mode == Mode.OWN ? "activeTroops" : "mode." + mode;
            sheet.button(new Rectangle(left, y, 125, 31), sheet.text(label), Style.of(mode() == mode),
                    () -> select(mode));
        }
    }

    void update(Inspection position) {
        view = position;
        select(mode);
    }

    Mode mode() {
        return mode;
    }

    void select(Mode value) {
        mode = value;
        var g = image.createGraphics();
        try {
            g.drawImage(mode == Mode.ARMIES ? grayMap : colorMap, 0, 0, null);
            Ink.smooth(g);
            for (var town : view.map().objects(Type.CASTLE)) {
                castle(g, town.origin());
            }
            switch (mode) {
                case ARMIES -> view.stackMarkers().forEach(stack -> army(g, stack));
                case SITES -> sites(g);
                case OWN -> own(g);
                case BAGS -> view.bagCells().forEach(cell -> mark(g, cell, Ink.GOLD));
                default -> { }
            }
        } finally {
            g.dispose();
        }
    }

    void draw(Graphics2D g, Camera camera, int x, int y) {
        g.drawImage(image, x, y, null);
        var frame = camera.viewport();
        frame.translate(x, y);
        g.setColor(Ink.NIGHT);
        g.drawRect(frame.x - 1, frame.y - 1, frame.width + 1, frame.height + 1);
        g.setColor(Color.WHITE);
        g.drawRect(frame.x, frame.y, frame.width - 1, frame.height - 1);
    }

    private BufferedImage background(boolean grayScale, List<RoadSegment> roads) {
        var buffer = new BufferedImage(MINI, MINI, BufferedImage.TYPE_INT_RGB);
        var g = buffer.createGraphics();
        try {
            terrain(g, grayScale);
            roads(g, grayScale, roads);
        } finally {
            g.dispose();
        }
        return buffer;
    }

    private void terrain(Graphics2D g, boolean grayScale) {
        for (int y = 0; y < view.map().size(); y++) {
            for (int x = 0; x < view.map().size(); x++) {
                var cell = new Cell(x, y);
                var color = Tiles.color(view.map().terrain(cell));
                if (grayScale) {
                    int gray = 95 + (color.getGreen() + color.getRed()) / 3;
                    color = new Color(gray, gray, gray);
                }
                g.setColor(color);
                g.fillRect(x * step, y * step, step, step);
            }
        }
    }

    private void roads(Graphics2D g, boolean grayScale, List<RoadSegment> roads) {
        // Общий контур прокрашивается один раз, поэтому на стыках нет тёмных точек.
        var path = new Path2D.Float();
        float center = step == 4 ? 2 : step - 0.5f;
        for (var road : roads) {
            var a = road.from();
            var b = road.to();
            path.moveTo(a.x() * step + center, a.y() * step + center);
            path.lineTo(b.x() * step + center, b.y() * step + center);
        }
        Ink.smooth(g);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        float width = step == 4 ? 1.8f : 1;
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(grayScale ? new Color(0x737373) : new Color(0x773D27));
        g.draw(path);
    }

    private void castle(Graphics2D g, Cell cell) {
        var color = switch (mode) {
            case OWNERS -> Ink.flag(view.ownerAt(cell).orElseThrow());
            case WORK -> view.ownCastle(cell).map(c -> c.order().isEmpty() ? Color.RED : Color.WHITE)
                    .orElse(Color.GRAY);
            default -> Color.GRAY;
        };
        int r = Math.max(2, step);
        int x = (cell.x() + 1) * step;
        int y = (cell.y() + 1) * step;
        g.setColor(Ink.NIGHT);
        g.fillRect(x - r - 1, y - r - 1, 2 * r + 2, 2 * r + 2);
        g.setColor(color);
        g.fillRect(x - r, y - r, 2 * r, 2 * r);
    }

    private void army(Graphics2D g, StackMarker stack) {
        double shift = stack.garrison() ? 1.0 : 0.5;
        double x = (stack.origin().x() + shift) * step;
        double y = (stack.origin().y() + shift) * step;
        double r = 3 * Math.sqrt(stack.size() / 8.0);
        g.setColor(stack.owner() == Owner.NEUTRAL ? Color.WHITE : Ink.flag(stack.owner()));
        g.fill(new java.awt.geom.Ellipse2D.Double(x - r, y - r, r * 2, r * 2));
    }

    private void own(Graphics2D g) {
        for (var assignment : view.ownOrders()) {
            var start = assignment.origin();
            var target = assignment.order().destination();
            g.setColor(Ink.NIGHT);
            g.drawLine(start.x() * step, start.y() * step, target.x() * step, target.y() * step);
            mark(g, target, Ink.GOLD);
        }
        for (var cell : view.ownStackCells()) {
            var stack = view.ownStack(cell).orElseThrow();
            boolean ready = stack.units().stream().anyMatch(unit -> unit.remainingMovement() > 0);
            mark(g, cell, ready ? Color.WHITE : Color.RED);
        }
    }

    private void sites(Graphics2D g) {
        view.guardedRuinsCells().forEach(cell -> mark(g, cell, new Color(0xD53948)));
        view.map().objects(Type.TEMPLE).forEach(object -> mark(g, object.origin(), Color.WHITE));
        view.map().objects(Type.LIBRARY).forEach(object -> mark(g, object.origin(), Ink.GOLD));
    }

    private void mark(Graphics2D g, Cell cell, Color color) {
        int x = cell.x() * step + step / 2;
        int y = cell.y() * step + step / 2;
        g.setColor(Ink.NIGHT);
        g.fillOval(x - 4, y - 4, 8, 8);
        g.setColor(color);
        g.fillOval(x - 3, y - 3, 6, 6);
    }
}
