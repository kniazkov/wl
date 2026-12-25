package com.kniazkov.war.ui.menu;

import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;

/**
 * Перед удалением показывает сведения именно той партии, которую выбрали в списке.
 * @param list список на заднем плане
 * @param entry выбранная запись
 * @param cancel вернуться без удаления
 * @param delete удалить карту и позицию
 */
public record DeletePage(SavesPage list, SaveEntry entry, Runnable cancel, Runnable delete) implements Page {
    @Override
    public void back() {
        cancel.run();
    }

    @Override
    public void draw(Sheet sheet) {
        list.draw(sheet);
        sheet.block();
        var g = sheet.pen();
        int x = sheet.width() / 2 - 320;
        int y = sheet.height() / 2 - 115;
        g.setColor(new Color(0, 0, 0, 140));
        g.fillRect(0, 0, sheet.width(), sheet.height());
        g.setColor(Ink.NIGHT);
        g.fillRoundRect(x, y, 640, 230, 16, 16);
        g.setColor(Ink.GOLD);
        g.drawRoundRect(x, y, 640, 230, 16, 16);
        sheet.center(sheet.text("deleteTitle", entry.number()), new Rectangle(x, y + 15, 640, 44),
                new Font(Font.SERIF, Font.BOLD, 26));
        var font = new Font(Font.SANS_SERIF, Font.PLAIN, 16);
        g.setColor(Ink.IVORY);
        sheet.center(SavesPage.description(sheet, entry), new Rectangle(x, y + 63, 640, 32), font);
        g.setColor(Ink.CORAL);
        sheet.center(sheet.text("deleteWarning"), new Rectangle(x, y + 103, 640, 32), font);
        sheet.button(new Rectangle(x + 78, y + 155, 232, 48), sheet.text("cancel"), Style.SELECTED, cancel);
        sheet.button(new Rectangle(x + 330, y + 155, 232, 48), sheet.text("delete"), Style.DANGER, delete);
    }
}
