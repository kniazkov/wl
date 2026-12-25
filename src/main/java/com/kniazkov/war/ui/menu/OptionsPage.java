package com.kniazkov.war.ui.menu;

import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Preferences;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import com.kniazkov.war.ui.desk.Words;
import java.awt.Font;
import java.awt.Rectangle;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/** Настройки принадлежат профилю и меняются только при применении. */
public final class OptionsPage implements Page {
    private final String path;
    private final String version;
    private final ToIntFunction<Boolean> limit;
    private final Runnable cancel;
    private final Consumer<Preferences> submit;
    private String language;
    private boolean full;
    private int scale;

    /**
     * Запоминает вызывающее меню.
     * @param current действующие настройки
     * @param path папка данных
     * @param version версия приложения
     * @param limit предел масштаба для окна или полного экрана
     * @param cancel вернуться без изменений
     * @param submit применить изменения
     */
    public OptionsPage(Preferences current, String path, String version, ToIntFunction<Boolean> limit,
                       Runnable cancel, Consumer<Preferences> submit) {
        this.path = path;
        this.version = version;
        this.limit = limit;
        this.cancel = cancel;
        this.submit = submit;
        language = current.language();
        full = current.fullscreen();
        scale = current.scale();
    }

    @Override
    public void back() {
        cancel.run();
    }

    @Override
    public void draw(Sheet sheet) {
        var layout = Layout.open(sheet, "settings");
        int x = layout.x() + 285;
        int y = layout.y() + 101;
        layout.section("language", 24, 129);
        int index = 0;
        for (var code : Words.languages()) {
            sheet.button(new Rectangle(x + 190 * index++, y, 179, 44), Words.language(code),
                    Style.of(code.equals(language)), () -> language = code);
        }
        layout.section("display", 24, 205);
        sheet.button(new Rectangle(x, y + 76, 179, 44), sheet.text("window"), Style.of(!full), () -> full = false);
        sheet.button(new Rectangle(x + 190, y + 76, 179, 44), sheet.text("full"), Style.of(full), () -> full = true);
        layout.section("scale", 24, 281);
        int maximum = limit.applyAsInt(full);
        for (int i = 0; i < 6; i++) {
            int value = i == 0 ? 0 : 75 + i * 25;
            String title = i == 0 ? sheet.text("auto") : value + " %";
            sheet.button(new Rectangle(x + 117 * i, y + 152, 107, 44), title,
                    value > maximum ? Style.DISABLED : Style.of(value == scale), () -> scale = value);
        }
        layout.section("directory", 24, 389);
        layout.section("version", 24, 439);
        sheet.pen().setColor(Ink.IVORY);
        sheet.center(path, new Rectangle(x, y + 260, 700, 46), new Font(Font.SANS_SERIF, Font.PLAIN, 16));
        Ink.label(sheet.pen(), version, x, y + 338, 16, Ink.IVORY);
        layout.footer(cancel, "apply", () -> submit.accept(new Preferences(language, full, scale)), true, "");
    }
}
