package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.util.function.Function;

/** Поверх карты работает только верхний диалог. */
interface Popup {
    void draw(Sheet sheet);

    void back();

    static Rectangle frame(Sheet sheet, int width, int height, String title, Runnable outside) {
        return frame(sheet, width, height, title, outside, (sheet.height() - height) / 2);
    }

    static Rectangle frame(Sheet sheet, int width, int height, String title, Runnable outside, int y) {
        sheet.block();
        var box = new Rectangle((sheet.width() - 288 - width) / 2, y, width, height);
        var g = sheet.pen();
        g.setColor(new Color(255, 255, 255, 26));
        g.fillRect(0, 0, sheet.width(), sheet.height());
        g.setColor(Ink.NIGHT);
        g.fillRoundRect(box.x, box.y, width, height, 16, 16);
        g.setColor(Ink.GOLD);
        g.drawRoundRect(box.x, box.y, width, height, 16, 16);
        sheet.center(title, new Rectangle(box.x, box.y + 9, width, 37),
                new Font(Font.SERIF, Font.BOLD, 22));
        if (outside != null) {
            sheet.tap(new Rectangle(0, 0, sheet.width(), sheet.height()), p -> {
                if (!box.contains(p)) {
                    outside.run();
                }
            });
        }
        return box;
    }

    static void line(Sheet sheet, String text, Rectangle box, int dy) {
        sheet.pen().setColor(Ink.IVORY);
        sheet.center(text, new Rectangle(box.x + 14, box.y + dy, box.width - 28, 29),
                new Font(Font.SANS_SERIF, Font.PLAIN, 16));
    }

    /** Сообщение с обязательным ответом или запрос подтверждения. */
    record Question(String title, Function<Sheet, String> text, String accept, Runnable yes,
                    String decline, Runnable no) implements Popup {
        @Override
        public void back() {
            if (no != null) {
                no.run();
            }
        }

        @Override
        public void draw(Sheet sheet) {
            var box = frame(sheet, 584, 162, sheet.text(title), no);
            line(sheet, text.apply(sheet), box, 52);
            int x = box.x + 172;
            if (no != null) {
                x += 138;
                sheet.button(new Rectangle(box.x + 34, box.y + 99, 240, 42), sheet.text(decline), Style.NORMAL, no);
            }
            sheet.button(new Rectangle(x, box.y + 99, 240, 42), sheet.text(accept), Style.SELECTED, yes);
        }
    }
}
