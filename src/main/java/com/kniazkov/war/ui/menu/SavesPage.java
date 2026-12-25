package com.kniazkov.war.ui.menu;

import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.LongConsumer;

/** Список сохранений без содержимого мира и ожидающих решений. */
public final class SavesPage implements Page {
    private static final int ROWS = 7;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy  HH:mm")
            .withZone(ZoneId.systemDefault());
    private final List<SaveEntry> entries;
    private final Runnable cancel;
    private final LongConsumer open;
    private final Rectangle area = new Rectangle();
    private int first;
    private int selected;
    private boolean failed;

    /**
     * Открывает каталог в порядке последнего сохранения.
     * @param entries непустой список
     * @param cancel возврат в меню
     * @param open открыть выбранную запись
     */
    public SavesPage(List<SaveEntry> entries, Runnable cancel, LongConsumer open) {
        this.entries = List.copyOf(entries);
        this.cancel = cancel;
        this.open = open;
    }

    /** Возвращает к той же строке при ошибке чтения всей позиции. */
    public void failed() {
        failed = true;
    }

    @Override
    public void back() {
        cancel.run();
    }

    @Override
    public void draw(Sheet sheet) {
        var layout = Layout.open(sheet, "resume");
        area.setBounds(layout.x(), layout.y() + 96, 1060, 399);
        layout.section("number", 10, 88);
        layout.section("saved", 120, 88);
        layout.section("player", 350, 88);
        layout.section("size", 565, 88);
        layout.section("round", 710, 88);
        layout.section("stage", 830, 88);
        for (int i = first; i < Math.min(entries.size(), first + ROWS); i++) {
            row(sheet, i);
        }
        if (entries.size() > ROWS) {
            scroll(sheet);
        }
        var current = entries.get(selected);
        String message = failed ? sheet.text("readError") : sheet.text("status." + current.status());
        layout.footer(cancel, "open", () -> open.accept(current.number()),
                current.status() == SaveEntry.Status.READY, message);
    }

    private void scroll(Sheet sheet) {
        int height = Math.max(28, area.height * ROWS / entries.size());
        int span = area.height - height;
        int count = entries.size() - ROWS;
        int x = area.x + 1050;
        sheet.pen().setColor(Ink.LINE);
        sheet.pen().fillRect(x, area.y, 6, area.height);
        sheet.pen().setColor(Ink.GOLD);
        sheet.pen().fillRoundRect(x - 2, area.y + first * span / count, 10, height, 8, 8);
        sheet.drag(new Rectangle(x - 6, area.y, 18, area.height), at ->
                first = Math.clamp(Math.round((at.y - area.y - height / 2.0) * count / span), 0, count));
    }

    private void row(Sheet sheet, int index) {
        var entry = entries.get(index);
        int y = area.y + 57 * (index - first);
        var box = new Rectangle(area.x, y, 1033, 49);
        sheet.button(box, "", Style.of(index == selected), () -> select(index));
        var color = index == selected ? Ink.NIGHT : Ink.IVORY;
        var g = sheet.pen();
        int x = area.x + 10;
        Ink.label(g, "#" + entry.number(), x, y + 30, 16, color);
        if (entry.details().isEmpty()) {
            Ink.label(g, sheet.text("status." + entry.status()), x + 110, y + 30, 16, color);
            return;
        }
        var detail = entry.details().orElseThrow();
        Ink.label(g, TIME.format(detail.saved()), x + 110, y + 30, 16, color);
        detail.human().ifPresent(side -> {
            g.setColor(Ink.flag(side));
            g.fillOval(x + 340, y + 15, 20, 20);
        });
        String role = detail.human().map(side -> sheet.text("side." + side)).orElseGet(() -> sheet.text("aiOnly"));
        Ink.label(g, role, x + 370, y + 30, 16, color);
        Ink.label(g, detail.size() + " × " + detail.size(), x + 555, y + 30, 16, color);
        Ink.label(g, String.valueOf(detail.round()), x + 700, y + 30, 16, color);
        String stage = detail.active().map(side -> sheet.text("side." + side))
                .orElseGet(() -> sheet.text("stage." + detail.stage()));
        Ink.label(g, stage, x + 820, y + 30, 16, color);
    }

    private void select(int index) {
        selected = Math.clamp(index, 0, entries.size() - 1);
        first = Math.clamp(first, selected - ROWS + 1, selected);
        failed = false;
    }

    @Override
    public void key(int code) {
        if (code == KeyEvent.VK_UP || code == KeyEvent.VK_DOWN) {
            select(selected + (code == KeyEvent.VK_UP ? -1 : 1));
        }
    }

    @Override
    public void wheel(int x, int y, int steps) {
        if (entries.size() > ROWS && area.contains(x, y)) {
            first = Math.clamp(first + steps, 0, entries.size() - ROWS);
        }
    }
}
