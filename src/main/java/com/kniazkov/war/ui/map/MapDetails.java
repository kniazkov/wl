package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/** Осмотр клетки в нижней полосе. Данные о производстве и гарнизоне выдаёт представление игрока. */
final class MapDetails {
    private record Town(Owner owner, int fortification, List<UnitType> garrison, List<UnitType> products,
                        OptionalInt knownTax) {
    }

    private final Inspection view;

    MapDetails(Inspection view) {
        this.view = view;
    }

    void draw(Sheet sheet, Cell cell, Rectangle area) {
        var g = sheet.pen();
        g.setColor(Ink.PANEL);
        g.fill(area);
        var name = caption(sheet, cell);
        String marker = "(" + cell.x() + ", " + cell.y() + ")";
        Ink.label(g, name + "   " + marker, 24, area.y + 36, 20, Ink.IVORY);
        var castle = castle(cell);
        if (castle.isPresent()) {
            town(sheet, castle.orElseThrow(), area);
            view.castle(cell).flatMap(town -> town.libraryEntry()).flatMap(entry -> entry.artifact())
                    .ifPresent(item -> line(sheet, area, 32, sheet.text("bonus." + item)));
        } else {
            Ink.label(g, sheet.text("tip"), 24, area.y + 70, 15, Ink.MUTED);
            if (view.ruins(cell).orElse(null) instanceof RuinsInspectionView.Known ruins) {
                var entry = ruins.entry();
                String prize = switch (entry.reward()) {
                    case GoldReward gold -> sheet.text("treasury", gold.amount());
                    case BonusReward bonus -> sheet.text("bonus." + bonus.bonus());
                    case UnitsReward group -> sheet.text("unit." + group.type().code()) + " × " + group.count();
                };
                line(sheet, area, 16, sheet.text("guardName", sheet.text("unit." + entry.guard().code())));
                line(sheet, area, 50, sheet.text("reward") + "    " + prize);
            }
            view.ownStack(cell).ifPresent(stack -> line(sheet, area, 38,
                    units(sheet, stack.units().stream().map(unit -> unit.type()).toList())));
            view.stack(cell).ifPresent(stack -> line(sheet, area, 38, units(sheet, stack.types())));
        }
    }

    void bar(Sheet sheet, Rectangle area, Playback playback, Squad squad, Orders orders) {
        if (playback.opposing()) {
            playback.column(sheet, area);
        } else if (squad.shown().isEmpty()) {
            draw(sheet, squad.cell(), area);
        } else {
            UnitCards.draw(sheet, area, squad.shown(), squad.members(), unit -> {
                if (orders.ready()) {
                    squad.toggle(unit);
                }
            });
        }
    }

    void overlay(Sheet sheet, Cell cell, Rectangle area, boolean modal) {
        if (cell == null || modal) {
            return;
        }
        sheet.block();
        var g = sheet.pen();
        g.setColor(new Color(255, 255, 255, 26));
        g.fillRect(0, 0, sheet.width(), sheet.height());
        draw(sheet, cell, area);
        g.setColor(Ink.GOLD);
        g.drawRect(area.x, area.y, area.width - 1, area.height - 1);
    }

    private Optional<Town> castle(Cell cell) {
        var own = view.ownCastle(cell);
        if (own.isPresent()) {
            var castle = own.orElseThrow();
            var troops = view.ownStack(cell).stream().flatMap(stack -> stack.units().stream())
                    .map(unit -> unit.type()).toList();
            return Optional.of(new Town(view.observer(), castle.fortification(), troops, castle.products(),
                    OptionalInt.of(castle.tax())));
        }
        return view.castle(cell).map(c -> new Town(c.owner(), c.fortification(), c.garrison(),
                c.products(), c.knownTax()));
    }

    private String caption(Sheet sheet, Cell cell) {
        var map = view.map();
        var site = map.objectAt(cell);
        if (site.isPresent()) {
            if (site.get().type() == MapObject.Type.RUINS) {
                return sheet.text(view.ruins(cell).orElseThrow() == RuinsInspectionView.TAKEN ? "empty" : "guarded");
            }
            return sheet.text("map." + site.get().type());
        }
        if (map.hasBridge(cell)) {
            return sheet.text("map.bridge");
        }
        return sheet.text(map.hasRoad(cell) ? "map.road" : "map." + map.terrain(cell));
    }

    private void town(Sheet sheet, Town castle, Rectangle area) {
        Owner owner = castle.owner();
        var name = owner instanceof Side side ? sheet.text("side." + side) : sheet.text("neutral");
        var info = name + "   ·   " + sheet.text("fort", castle.fortification());
        if (castle.knownTax().isPresent()) {
            info += "   ·   " + sheet.text("taxes", castle.knownTax().getAsInt());
        }
        sheet.pen().setColor(Ink.flag(owner));
        sheet.pen().fillOval(24, area.y + 58, 15, 15);
        Ink.label(sheet.pen(), info, 48, area.y + 71, 14, Ink.MUTED);
        line(sheet, area, 16, sheet.text("troops") + "    " + units(sheet, castle.garrison()));
        line(sheet, area, 50, sheet.text("products") + "    " + units(sheet, castle.products()));
    }

    private void line(Sheet sheet, Rectangle area, int dy, String value) {
        sheet.pen().setColor(Ink.GOLD);
        sheet.center(value, new Rectangle(354, area.y + dy, area.width - 370, 30),
                new Font(Font.SANS_SERIF, Font.PLAIN, 15));
    }

    private String units(Sheet sheet, List<UnitType> types) {
        if (types.isEmpty()) {
            return "—";
        }
        return types.stream().distinct().map(type -> {
            long count = types.stream().filter(other -> other == type).count();
            String name = sheet.text("unit." + type.code());
            return count == 1 ? name : name + " ×" + count;
        }).collect(Collectors.joining(", "));
    }
}
