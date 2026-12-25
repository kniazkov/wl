package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Color;
import java.awt.Font;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Optional;

import static com.kniazkov.war.ui.map.Camera.MINI;

/** Обзор подтверждённой позиции. Выбор клетки не отправляет приказ. */
public final class MapPage implements Page {
    private final long number;
    private final PlayerPosition position;
    private final long gold;
    private final Budget forecast;
    private final Runnable menu;
    private final String side;
    private final Landscape world;
    private final Overview mini;
    private final MapDetails details;
    private final Camera camera;
    private final Cell home;
    private Cell selected;
    private Cell temporary;
    private boolean top;

    /**
     * Открывает карту от лица человека с фокусом на его стартовом замке.
     * @param number номер партии
     * @param position сведения, доступные этой стороне
     * @param gold казна
     * @param forecast следующий расчёт
     * @param menu открыть игровое меню
     */
    public MapPage(long number, PlayerPosition position, long gold, Budget forecast, Runnable menu) {
        this.number = number;
        this.position = position;
        this.gold = gold;
        this.forecast = forecast;
        this.menu = menu;
        var view = position.inspection();
        side = "side." + view.observer();
        int size = view.map().size();
        home = view.startingCastle().orElse(new Cell(size / 2, size / 2));
        selected = home;
        camera = new Camera(size, home);
        world = new Landscape(view);
        mini = new Overview(view);
        details = new MapDetails(view);
    }

    @Override
    public void draw(Sheet sheet) {
        int width = sheet.width() - 288;
        int height = sheet.height() - 96;
        camera.fit(width, height);
        var area = new Rectangle(0, 0, width, height);
        world.draw(sheet.pen(), camera, area, selected);
        sheet.drag(area, p -> {
            if (area.contains(p)) {
                camera.cell(p).ifPresent(this::inspect);
            }
        });
        details.draw(sheet, selected, new Rectangle(0, height, width, 96));
        finances(sheet, width);
        sidebar(sheet, width + 16);
        if (temporary != null) {
            sheet.block();
            var g = sheet.pen();
            g.setColor(new Color(255, 255, 255, 26));
            g.fillRect(0, 0, sheet.width(), sheet.height());
            int y = top ? 50 : height - 124;
            details.draw(sheet, temporary, new Rectangle(0, y, width, 96));
            g.setColor(Ink.GOLD);
            g.drawRect(0, y, width - 1, 95);
        }
    }

    @Override
    public void inspect(Optional<Point> point) {
        temporary = point.flatMap(camera::cell).map(this::origin).orElse(null);
        top = point.isPresent() && point.orElseThrow().y > camera.height() / 2;
    }

    private void inspect(Cell cell) {
        selected = origin(cell);
    }

    private Cell origin(Cell cell) {
        var site = position.inspection().map().objectAt(cell);
        return site.isEmpty() ? cell : site.orElseThrow().origin();
    }

    private void sidebar(Sheet sheet, int x) {
        var pen = sheet.pen();
        mini.draw(pen, camera, x, 16);
        sheet.drag(new Rectangle(x, 16, MINI, MINI), p -> camera.navigate(p.x - x, p.y - 16));
        for (var mode : Overview.Mode.values()) {
            int left = x + mode.ordinal() % 2 * 131;
            int top = 287 + mode.ordinal() / 2 * 41;
            sheet.button(new Rectangle(left, top, 125, 35), sheet.text("mode." + mode), Style.of(mini.mode() == mode),
                    () -> mini.select(mode));
        }
        int y = sheet.height() - 186;
        if (y >= 478) {
            pen.setColor(Ink.LINE);
            pen.drawLine(x, 426, x + MINI, 426);
            pen.setColor(Ink.MUTED);
            sheet.center(sheet.text("mapMode") + "   ·   " + sheet.text(side),
                    new Rectangle(x, 436, MINI, 30), new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        }
        pen.setColor(Ink.GOLD);
        sheet.center(sheet.text("viewer", number), new Rectangle(x, y, MINI, 29),
                new Font(Font.SERIF, Font.BOLD, 19));
        pen.setColor(Ink.MUTED);
        sheet.center(sheet.text("tip2"), new Rectangle(x, y + 29, MINI, 26),
                new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        sheet.button(new Rectangle(x, y + 64, MINI, 44), sheet.text("home"),
                position.inspection().startingCastle().isPresent() ? Style.NORMAL : Style.DISABLED, this::reset);
        sheet.button(new Rectangle(x, y + 120, MINI, 48), sheet.text("menu"), Style.SELECTED, menu);
    }

    private void finances(Sheet sheet, int width) {
        var g = sheet.pen();
        var amounts = List.of(sheet.text("round") + " " + position.round(), "● " + gold, "▦ +" + forecast.taxes(),
                "♞ −" + forecast.salaries(), "Σ " + String.format("%+d", forecast.balance()));
        int x = width - 20;
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        for (int i = amounts.size() - 1; i >= 0; i--) {
            String amount = amounts.get(i);
            x -= g.getFontMetrics().stringWidth(amount);
            g.setColor(Ink.IVORY);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    g.drawString(amount, x + dx, 31 + dy);
                }
            }
            g.setColor(i == amounts.size() - 1 && forecast.shortfall(gold) ? Color.RED : Ink.NIGHT);
            g.drawString(amount, x, 31);
            x -= 20;
        }
    }

    private void reset() {
        camera.move(home);
        selected = home;
    }

    @Override
    public void back() {
        if (temporary == null) {
            menu.run();
        }
    }

    @Override
    public void key(int code) {
        if (temporary != null) {
            return;
        }
        switch (code) {
            case KeyEvent.VK_UP -> camera.pan(0, -1);
            case KeyEvent.VK_DOWN -> camera.pan(0, 1);
            case KeyEvent.VK_LEFT -> camera.pan(-1, 0);
            case KeyEvent.VK_RIGHT -> camera.pan(1, 0);
            case KeyEvent.VK_HOME -> reset();
            default -> { }
        }
    }
}
