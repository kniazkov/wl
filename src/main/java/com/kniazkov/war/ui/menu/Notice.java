package com.kniazkov.war.ui.menu;

import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Font;
import java.awt.Rectangle;

/** Полноэкранное сообщение. Пока идёт запись, нет ни отмены, ни повторного запуска. */
public final class Notice implements Page {
    private final String title;
    private final String detail;
    private final String button;
    private final Runnable back;
    private final Runnable retry;
    private final int size;
    private int count;

    /**
     * Строит сообщение об ошибке или ожидании.
     * @param title ключ заголовка
     * @param detail дополнительный текст
     * @param button ключ кнопки выхода
     * @param back действие при выходе
     * @param retry повтор операции при наличии такой возможности
     */
    public Notice(String title, String detail, String button, Runnable back, Runnable retry) {
        this.title = title;
        this.detail = detail;
        this.button = button;
        this.back = back;
        this.retry = retry;
        size = 0;
    }

    /**
     * Начинает показ прогресса одной генерации.
     * @param size сторона карты
     * @param cancel отмена
     */
    public Notice(int size, Runnable cancel) {
        title = "create";
        detail = "";
        button = "cancel";
        back = cancel;
        retry = null;
        this.size = size;
    }

    /**
     * Меняет счётчик выполненных попыток.
     * @param completed число учтённых карт
     */
    public void progress(int completed) {
        count = completed;
    }

    @Override
    public void back() {
        if (back != null) {
            back.run();
        }
    }

    @Override
    public void draw(Sheet sheet) {
        int x = sheet.width() / 2;
        int y = sheet.height() / 2;
        sheet.pen().setColor(Ink.GOLD);
        sheet.center(sheet.text(title), new Rectangle(x - 500, y - 116, 1000, 54), new Font(Font.SERIF, Font.BOLD, 34));
        sheet.pen().setColor(Ink.IVORY);
        String message = size > 0 ? sheet.text("counter", size, size, count, 128) : detail;
        sheet.center(message, new Rectangle(x - 540, y - 46, 1080, 36), new Font(Font.SANS_SERIF, Font.PLAIN, 17));
        if (back != null) {
            int left = retry == null ? x - 108 : x - 224;
            sheet.button(new Rectangle(left, y + 46, 216, 48), sheet.text(button), Style.NORMAL, back);
        }
        if (retry != null) {
            sheet.button(new Rectangle(x + 8, y + 46, 216, 48), sheet.text("retry"), Style.SELECTED, retry);
        }
    }
}
