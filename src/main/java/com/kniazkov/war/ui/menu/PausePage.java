package com.kniazkov.war.ui.menu;

import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Color;
import java.awt.Rectangle;

/**
 * Меню обзора. Выбранная клетка и положение камеры остаются в самой странице карты.
 * @param map прежний экран
 * @param resume продолжить осмотр
 * @param settings открыть настройки
 * @param menu закрыть карту
 * @param quit выход
 */
public record PausePage(Page map, Runnable resume, Runnable settings, Runnable menu, Runnable quit) implements Page {
    @Override
    public void back() {
        resume.run();
    }

    @Override
    public void draw(Sheet sheet) {
        map.draw(sheet);
        sheet.block();
        int x = sheet.width() / 2 - 156;
        int y = sheet.height() / 2 - 148;
        var pen = sheet.pen();
        pen.setColor(new Color(255, 255, 255, 26));
        pen.fillRect(0, 0, sheet.width(), sheet.height());
        pen.setColor(Ink.NIGHT);
        pen.fillRoundRect(x, y, 312, 296, 16, 16);
        pen.setColor(Ink.GOLD);
        pen.drawRoundRect(x, y, 312, 296, 16, 16);
        sheet.button(new Rectangle(x + 30, y + 27, 252, 49), sheet.text("return"), Style.SELECTED, resume);
        sheet.button(new Rectangle(x + 30, y + 91, 252, 49), sheet.text("settings"), Style.NORMAL, settings);
        sheet.button(new Rectangle(x + 30, y + 155, 252, 49), sheet.text("main"), Style.NORMAL, menu);
        sheet.button(new Rectangle(x + 30, y + 219, 252, 49), sheet.text("exit"), Style.NORMAL, quit);
    }
}
