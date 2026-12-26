package com.kniazkov.war.ui.menu;

import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import java.awt.Font;
import java.awt.Rectangle;
import java.util.Objects;

/** Полноэкранный ход подготовки: определённый объём или штриховка без ложной доли выполнения. */
public final class ProgressPage implements Page {
    private final String title;
    private final Runnable cancel;
    private ProgressStatus status;

    /**
     * Создаёт страницу одного процесса подготовки.
     * @param title ключ заголовка
     * @param initial начальный этап
     * @param cancel действие отмены, если оно доступно
     */
    public ProgressPage(String title, ProgressStatus initial, Runnable cancel) {
        this.title = title;
        this.cancel = cancel;
        status = Objects.requireNonNull(initial, "initial");
    }

    /**
     * Принимает очередное состояние в потоке окна.
     * @param value реальные сведения об этапе
     */
    public void update(ProgressStatus value) {
        status = Objects.requireNonNull(value, "value");
    }

    /** {@return отображаемое состояние текущего этапа} */
    public ProgressStatus status() {
        return status;
    }

    @Override
    public void back() {
        if (cancel != null) {
            cancel.run();
        }
    }

    @Override
    public void draw(Sheet sheet) {
        int x = sheet.width() / 2;
        int y = sheet.height() / 2;
        sheet.pen().setColor(Ink.GOLD);
        sheet.center(sheet.text(title), new Rectangle(x - 500, y - 158, 1000, 54),
                new Font(Font.SERIF, Font.BOLD, 34));
        label(sheet, x, y - 94, sheet.text(status.stage()), 23);
        status.count().ifPresentOrElse(count -> counted(sheet, x, y - 47, "progress.completed", count),
                () -> indefinite(sheet, x, y - 47));
        status.assessment().ifPresent(inner -> {
            counted(sheet, x, y + 17, "progress.models",
                    new ProgressStatus.Count(inner.models(), inner.totalModels()));
            if (inner.totalFighters() > 0) {
                counted(sheet, x, y + 81, "progress.fighters",
                        new ProgressStatus.Count(inner.fighters(), inner.totalFighters()));
            }
        });
        if (cancel != null) {
            sheet.button(new Rectangle(x - 108, y + 160, 216, 48), sheet.text("cancel"),
                    Sheet.Style.NORMAL, cancel);
        }
    }

    private static void label(Sheet sheet, int x, int y, String text, int size) {
        sheet.pen().setColor(Ink.IVORY);
        sheet.center(text, new Rectangle(x - 500, y, 1000, 32), new Font(Font.SANS_SERIF, Font.PLAIN, size));
    }

    private static void counted(Sheet sheet, int x, int y, String key, ProgressStatus.Count count) {
        label(sheet, x, y, sheet.text(key, count.completed(), count.total()), 17);
        var area = new Rectangle(x - 220, y + 36, 440, 12);
        track(sheet, area);
        int width = count.total() == 0 ? area.width : (int) ((long) area.width * count.completed() / count.total());
        if (width > 0) {
            sheet.pen().setColor(Ink.GOLD);
            sheet.pen().fillRoundRect(area.x, area.y, width, area.height, 6, 6);
        }
    }

    private static void indefinite(Sheet sheet, int x, int y) {
        label(sheet, x, y, sheet.text("progress.unknown"), 17);
        var area = new Rectangle(x - 220, y + 36, 440, 12);
        track(sheet, area);
        // Равномерная штриховка не выражает ни долю, ни оценку оставшегося времени.
        var pen = sheet.pen();
        pen.setColor(Ink.DIM);
        for (int left = area.x + 6; left < area.x + area.width - 12; left += 15) {
            pen.drawLine(left, area.y + area.height - 3, left + 6, area.y + 3);
        }
    }

    private static void track(Sheet sheet, Rectangle area) {
        var pen = sheet.pen();
        pen.setColor(Ink.PANEL);
        pen.fillRoundRect(area.x, area.y, area.width, area.height, 6, 6);
        pen.setColor(Ink.LINE);
        pen.drawRoundRect(area.x, area.y, area.width, area.height, 6, 6);
    }
}
