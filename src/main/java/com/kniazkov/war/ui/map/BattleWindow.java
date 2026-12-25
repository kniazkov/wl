package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.figure.Figure;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

/** Защита заполняет ряды снизу вверх. Размер окна определяется начальным строем. */
final class BattleWindow {
    private static final int COLUMNS = 8;
    private static final int GAP = 22;
    private static final int PAD = 18;
    private final DuelSequence sequence;
    private final int rows;
    private final int columns;

    BattleWindow(DuelSequence sequence) {
        this.sequence = sequence;
        var fight = sequence.battle();
        rows = Math.ceilDiv(fight.defenders().size(), COLUMNS) + 1;
        columns = Math.min(COLUMNS, Math.max(fight.defenders().size(), fight.attackers().size()));
    }

    Rectangle bounds(int width, int height) {
        int step = Math.min(columns == 1 ? 120 : 106,
                Math.min((width - 2 * PAD) / columns, (height - GAP - 2 * PAD) / rows));
        int w = step * columns + 2 * PAD;
        int h = step * rows + GAP + 2 * PAD;
        return new Rectangle((width - w) / 2, (height - h) / 2, w, h);
    }

    Rectangle draw(Sheet sheet, boolean veil) {
        sheet.block();
        var box = bounds(sheet.width() - 288, sheet.height() - 96);
        var g = (Graphics2D) sheet.pen().create();
        try {
            if (veil) {
                g.setColor(new Color(255, 255, 255, 26));
                g.fillRect(0, 0, sheet.width(), sheet.height());
            }
            g.setColor(new Color(0xFFFDF6));
            g.fill(box);
            g.setColor(Ink.NIGHT);
            g.setStroke(new BasicStroke(3));
            g.draw(box);
            var battle = sequence.battle();
            drawLine(g, box, battle.defender(), battle.defenders(), false);
            drawLine(g, box, battle.side(), battle.attackers(), true);
        } finally {
            g.dispose();
        }
        return box;
    }

    private void drawLine(Graphics2D g, Rectangle box, Owner side, List<UnitType> units, boolean attacker) {
        int step = (box.width - PAD * 2) / columns;
        int size = step * 5 / 6;
        int bottom = box.y + box.height - PAD - step / 2;
        for (int i = 0; i < units.size(); i++) {
            int x = box.x + PAD + step / 2 + i % COLUMNS * step;
            int y = attacker ? bottom : bottom - GAP - (1 + i / COLUMNS) * step;
            if (sequence.crossed(attacker, i)) {
                Figure.swords(g, x, y, size);
            } else if (!sequence.vacant(attacker, i)) {
                Figure.draw(g, units.get(i), Ink.flag(side), x, y, size);
            }
        }
    }
}
