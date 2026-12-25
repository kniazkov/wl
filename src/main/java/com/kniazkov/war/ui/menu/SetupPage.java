package com.kniazkov.war.ui.menu;

import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares.Group;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import com.kniazkov.war.ui.newgame.NewGameSettings;
import com.kniazkov.war.ui.newgame.NewGameSettings.Control;
import java.awt.Rectangle;
import java.util.function.Consumer;

/** Редактор параметров одной новой партии. При возврате после отмены хранит все положения регуляторов. */
public final class SetupPage implements Page {
    private final NewGameSettings game = new NewGameSettings();
    private final Runnable cancel;
    private final Consumer<NewGame> start;
    private Geography lost;

    /**
     * Открывает исходные параметры без участников.
     * @param cancel возврат в меню
     * @param start создание карты по снимку
     */
    public SetupPage(Runnable cancel, Consumer<NewGame> start) {
        this.cancel = cancel;
        this.start = start;
    }

    @Override
    public void back() {
        cancel.run();
    }

    @Override
    public void draw(Sheet sheet) {
        var layout = Layout.open(sheet, "new");
        layout.section("size", 0, 89);
        layout.section("type", 0, 173);
        layout.section("terrain", 0, 273);
        layout.section("players", 610, 89);
        var pen = sheet.pen();
        pen.setColor(Ink.LINE);
        pen.drawLine(layout.x() + 580, layout.y() + 80, layout.x() + 580, layout.y() + 484);
        sizes(layout);
        geography(layout);
        sliders(layout);
        density(layout);
        players(layout);
        String hint = game.canStart() ? "" : sheet.text("playersNeeded");
        if (game.spectating()) {
            hint = sheet.text("allComputers");
        }
        layout.footer(cancel, game.spectating() ? "observe" : "start", () -> start.accept(game.snapshot()),
                game.canStart(), hint);
    }

    private void sizes(Layout layout) {
        for (var size : Size.values()) {
            int x = layout.x() + 184 * size.ordinal();
            layout.sheet().button(new Rectangle(x, layout.y() + 101, 176, 39),
                    size.length() + " × " + size.length(), Style.of(size == game.map().size()),
                    () -> game.resize(size));
        }
    }

    private void geography(Layout layout) {
        var sheet = layout.sheet();
        for (var type : Geography.values()) {
            int x = layout.x() + type.ordinal() * 138;
            boolean enabled = type.available(game.map().shares());
            String name = sheet.text("geo." + type);
            if (!enabled) {
                name += " ≥" + type.minimumWater() + "%";
            }
            sheet.button(new Rectangle(x, layout.y() + 184, 131, 39), name,
                    enabled ? Style.of(type == game.map().geography()) : Style.DISABLED, () -> choose(type));
        }
        if (lost != null) {
            String message = sheet.text("lost", sheet.text("geo." + lost), lost.minimumWater());
            Ink.label(sheet.pen(), message, layout.x(), layout.y() + 243, 13, Ink.CORAL);
        }
    }

    private void choose(Geography type) {
        lost = null;
        game.select(type);
    }

    private void sliders(Layout layout) {
        int x = layout.x() + 193;
        var g = layout.sheet().pen();
        for (var group : Group.values()) {
            int y = layout.y() + 294 + 29 * group.ordinal();
            int value = game.map().shares().share(group);
            int length = group.maximum() - group.minimum();
            int progress = 275 * (value - group.minimum()) / length;
            Ink.label(g, layout.sheet().text("land." + group), layout.x(), y + 5, 15, Ink.IVORY);
            Ink.label(g, value + " %", x + 301, y + 5, 15, Ink.IVORY);
            g.setColor(Ink.LINE);
            g.fillRoundRect(x, y - 2, 275, 5, 5, 5);
            g.setColor(Ink.GOLD);
            g.fillRoundRect(x, y - 2, progress, 5, 5, 5);
            g.fillOval(x + progress - 7, y - 7, 15, 15);
            layout.sheet().drag(new Rectangle(x - 10, y - 12, 295, 25), at -> {
                int delta = Math.clamp(at.x - x, 0, 275);
                int adjusted = group.minimum() + 5 * Math.round(length * delta / 1375f);
                game.adjust(group, adjusted).ifPresent(type -> lost = type);
                if (lost != null && lost.available(game.map().shares())) {
                    lost = null;
                }
            });
        }
    }

    private void density(Layout layout) {
        if (!game.densityVisible()) {
            layout.section("fixed", 0, 452);
            return;
        }
        var map = game.map();
        for (int index = 0; index < 2; index++) {
            int x = layout.x() + index * 283;
            boolean castles = index == 0;
            layout.section(castles ? "castles" : "ruins", x - layout.x(), 428);
            var selected = castles ? map.castles() : map.ruins();
            for (var value : Density.values()) {
                var box = new Rectangle(x + 89 * value.ordinal(), layout.y() + 441, 84, 38);
                layout.sheet().button(box, layout.sheet().text("density." + value), Style.of(selected == value),
                        () -> game.densities(castles ? value : map.castles(), castles ? map.ruins() : value));
            }
        }
    }

    private void players(Layout layout) {
        var sheet = layout.sheet();
        int x = layout.x() + 610;
        for (var side : Side.values()) {
            int y = layout.y() + 103 + 48 * side.ordinal();
            var g = sheet.pen();
            g.setColor(Ink.flag(side));
            g.fillRoundRect(x, y + 6, 21, 25, 6, 6);
            g.setColor(Ink.MUTED);
            g.drawRoundRect(x, y + 6, 21, 25, 6, 6);
            Ink.label(g, sheet.text("side." + side), x + 33, y + 24, 15, Ink.IVORY);
            for (var control : Control.values()) {
                var area = new Rectangle(x + 156 + control.ordinal() * 100, y, 94, 37);
                sheet.button(area, sheet.text("control." + control), Style.of(game.control(side) == control),
                        () -> game.assign(side, control));
            }
        }
    }
}
