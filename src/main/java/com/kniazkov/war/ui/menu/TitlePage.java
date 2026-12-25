package com.kniazkov.war.ui.menu;

import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

/** Первое окно после проверки каталога. Автоматической загрузки последней партии нет. */
public final class TitlePage implements Page {
    private final String version;
    private final boolean hasGames;
    private final Runnable start;
    private final Runnable list;
    private final Runnable settings;
    private final Runnable quit;
    private BufferedImage artwork;

    /**
     * Подключает доступные действия.
     * @param version версия приложения
     * @param hasGames есть записи для просмотра
     * @param start новая партия
     * @param list список сохранений
     * @param settings настройки
     * @param quit выход
     */
    public TitlePage(String version, boolean hasGames, Runnable start, Runnable list,
                     Runnable settings, Runnable quit) {
        this.version = version;
        this.hasGames = hasGames;
        this.start = start;
        this.list = list;
        this.settings = settings;
        this.quit = quit;
    }

    @Override
    public void draw(Sheet sheet) {
        int split = Math.max(414, sheet.width() / 3);
        int width = sheet.width() - split;
        int h = sheet.height();
        if (artwork == null || artwork.getWidth() != width || artwork.getHeight() != h) {
            artwork = new Horizon(width, h).image();
        }
        var g = sheet.pen();
        g.drawImage(artwork, split, 0, null);
        g.setColor(Ink.GOLD);
        g.drawLine(split, 0, split, h);
        g.drawRect(16, 16, sheet.width() - 33, h - 33);
        int y = h / 2 - 202;
        sheet.center("WL", new Rectangle(0, y - 25, split, 99), new Font(Font.SERIF, Font.BOLD, 94));
        g.fillPolygon(new int[] {split / 2 - 5, split / 2, split / 2 + 5, split / 2},
                new int[] {y + 89, y + 83, y + 89, y + 95}, 4);
        g.drawLine(split / 2 - 102, y + 89, split / 2 - 14, y + 89);
        g.drawLine(split / 2 + 14, y + 89, split / 2 + 102, y + 89);
        int x = split / 2 - 136;
        sheet.button(new Rectangle(x, y + 146, 272, 53), sheet.text("new"), Style.SELECTED, start);
        sheet.button(new Rectangle(x, y + 212, 272, 53), sheet.text("resume"),
                hasGames ? Style.NORMAL : Style.DISABLED, list);
        sheet.button(new Rectangle(x, y + 278, 272, 53), sheet.text("settings"), Style.NORMAL, settings);
        sheet.button(new Rectangle(x, y + 344, 272, 53), sheet.text("quit"), Style.NORMAL, quit);
        g.setColor(Ink.DIM);
        sheet.center(version, new Rectangle(0, h - 64, split, 32), new Font(Font.SANS_SERIF, Font.PLAIN, 13));
    }
}
