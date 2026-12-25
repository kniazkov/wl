package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Восемь карточек в ряду. Над гербом сила, под названием остаток движения. */
final class UnitCards {
    private UnitCards() {
    }

    static void draw(Sheet sheet, Rectangle area, List<Unit> units, Set<UnitId> chosen, Consumer<Unit> toggle) {
        var g = sheet.pen();
        int width = Math.min(123, area.width / 8);
        int start = area.x + (area.width - width * 8) / 2;
        g.setColor(Ink.PANEL);
        g.fill(area);
        for (int i = 0; i < area.height / 96 * 8; i++) {
            var box = new Rectangle(start + width * (i % 8) + 3, area.y + 96 * (i / 8) + 5, width - 7, 85);
            g.setColor(Ink.NIGHT);
            g.fillRoundRect(box.x, box.y, box.width, box.height, 9, 9);
            if (i < units.size()) {
                var unit = units.get(i);
                card(sheet, box, unit, chosen.contains(unit.id()));
                sheet.click(box, () -> toggle.accept(unit));
            }
        }
    }

    static void opposing(Sheet sheet, Rectangle bar, Side owner, List<UnitType> units) {
        var g = sheet.pen();
        int width = Math.min(123, bar.width / 8);
        g.setColor(Ink.PANEL);
        g.fill(bar);
        for (int i = 0; i < units.size(); i++) {
            var unit = units.get(i);
            int x = (bar.width - width * 8) / 2 + i * width;
            g.setColor(Ink.NIGHT);
            g.fillRoundRect(x + 3, bar.y + 5, width - 7, 85, 9, 9);
            shield(g, x + width / 2, bar.y + 16, Ink.flag(owner), unit);
            g.setColor(Ink.IVORY);
            sheet.center(sheet.text("unit." + unit.code()), new Rectangle(x, bar.y + 52, width, 27),
                    new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        }
    }

    private static void card(Sheet sheet, Rectangle box, Unit unit, boolean active) {
        var g = sheet.pen();
        int x = box.x;
        int y = box.y;
        g.setColor(active ? new Color(0x285256) : new Color(0x3A4849));
        g.fillRoundRect(x, y, box.width, box.height, 9, 9);
        g.setColor(active ? Ink.GOLD : Ink.DIM);
        g.drawRoundRect(x, y, box.width, box.height, 9, 9);
        int mid = x + box.width / 2;
        shield(g, mid, y + 6, active ? Ink.flag(unit.owner()) : Ink.DIM, unit.type());
        Ink.label(g, String.valueOf(unit.strength()), x + box.width - 19, y + 20, 16, Ink.IVORY);
        g.setColor(active ? Ink.IVORY : Ink.MUTED);
        sheet.center(sheet.text("unit." + unit.type().code()), new Rectangle(x, y + 38, box.width, 20),
                new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        g.setColor(active ? Ink.GOLD : Ink.MUTED);
        sheet.center(String.valueOf(unit.remainingMovement()), new Rectangle(x, y + 56, box.width, 27),
                new Font(Font.SANS_SERIF, Font.BOLD, 20));
    }

    private static void shield(Graphics2D g, int x, int y, Color color, UnitType unit) {
        g.translate(x, y);
        g.setColor(Ink.IVORY);
        g.fillPolygon(new int[] {-14, 14, 12, 0, -12}, new int[] {1, 1, 21, 31, 21}, 5);
        g.setColor(color);
        g.fillPolygon(new int[] {-12, 12, 10, 0, -10}, new int[] {3, 3, 20, 28, 20}, 5);
        g.setColor(Ink.IVORY);
        if (unit.canCarryBonuses()) {
            g.fillPolygon(new int[] {-9, -5, 0, 5, 9, 7, -7}, new int[] {8, 13, 6, 13, 8, 19, 19}, 7);
        } else if (unit.canFly()) {
            g.fillPolygon(new int[] {-10, 0, 10, 6, 0, -6}, new int[] {7, 14, 7, 16, 21, 16}, 6);
        } else {
            g.fillPolygon(new int[] {-3, 0, 3, 2, -2}, new int[] {10, 5, 10, 16, 16}, 5);
            g.fillRect(-6, 16, 12, 2);
            g.fillRect(-1, 18, 2, 5);
        }
        g.translate(-x, -y);
    }
}
