package com.kniazkov.war.ui.menu;

import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Font;
import java.awt.Rectangle;

record Layout(Sheet sheet, int x, int y) {
    static Layout open(Sheet sheet, String key) {
        int x = (sheet.width() - 1060) / 2;
        int y = (sheet.height() - 580) / 2;
        var pen = sheet.pen();
        pen.setFont(new Font(Font.SERIF, Font.BOLD, 32));
        pen.setColor(Ink.IVORY);
        pen.drawString(sheet.text(key), x, y + 39);
        pen.setColor(Ink.LINE);
        pen.drawLine(x, y + 60, x + 1060, y + 60);
        pen.drawLine(x, y + 505, x + 1060, y + 505);
        Ink.label(pen, "WL", x + 1021, y + 36, 21, Ink.GOLD);
        return new Layout(sheet, x, y);
    }

    void actions(Runnable back, String key, Runnable submit, boolean enabled) {
        sheet.button(new Rectangle(x, y + 519, 150, 48), sheet.text("back"), Style.NORMAL, back);
        sheet.button(new Rectangle(x + 871, y + 519, 189, 48), sheet.text(key),
                enabled ? Style.SELECTED : Style.DISABLED, submit);
    }

    void footer(Runnable back, String key, Runnable submit, boolean enabled, String message) {
        actions(back, key, submit, enabled);
        sheet.pen().setColor(Ink.MUTED);
        sheet.center(message, new Rectangle(x + 158, y + 519, 700, 48), new Font(Font.SANS_SERIF, Font.PLAIN, 15));
    }

    void section(String key, int left, int top) {
        Ink.label(sheet.pen(), sheet.text(key), x + left, y + top, 16, Ink.GOLD);
    }
}
