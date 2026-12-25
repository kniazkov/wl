package com.kniazkov.war.ui.desk;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static com.kniazkov.war.ui.desk.Ink.DIM;
import static com.kniazkov.war.ui.desk.Ink.GOLD;
import static com.kniazkov.war.ui.desk.Ink.IVORY;
import static com.kniazkov.war.ui.desk.Ink.LINE;
import static com.kniazkov.war.ui.desk.Ink.NIGHT;
import static com.kniazkov.war.ui.desk.Ink.PANEL;

/** Разметка одного кадра с общими координатами для мыши и рисования. */
public final class Sheet {
    /** Состояние кнопки. */
    public enum Style {
        /** Обычная команда. */
        NORMAL,
        /** Основное действие или выбранное значение. */
        SELECTED,
        /** Необратимое действие. */
        DANGER,
        /** Недоступная команда. */
        DISABLED;

        /**
         * Выбирает вид переключателя.
         * @param selected текущее положение
         * @return оформление
         */
        public static Style of(boolean selected) {
            return selected ? SELECTED : NORMAL;
        }
    }

    record Pan(Predicate<Point> allowed, BiConsumer<Integer, Integer> shift) {
    }

    record Zone(Rectangle area, Runnable click, Consumer<Point> drag, Consumer<Point> tap, Pan pan) {
    }

    private final Graphics2D pen;
    private final Words words;
    private final int width;
    private final int height;
    private final Point mouse;
    private final List<Zone> zones = new ArrayList<>();

    Sheet(Graphics2D pen, Words words, int width, int height, Point mouse) {
        this.pen = pen;
        this.words = words;
        this.width = width;
        this.height = height;
        this.mouse = mouse;
    }

    /** Убирает все области нижнего окна перед добавлением кнопок меню. */
    public void block() {
        zones.clear();
    }

    List<Zone> zones() {
        return List.copyOf(zones);
    }

    /** {@return контекст текущего кадра} */
    public Graphics2D pen() {
        return pen;
    }

    /** {@return ширина в единицах интерфейса} */
    public int width() {
        return width;
    }

    /** {@return высота в единицах интерфейса} */
    public int height() {
        return height;
    }

    /**
     * Находит надпись для текущего языка.
     * @param key имя надписи
     * @param args значения параметров
     * @return текст
     */
    public String text(String key, Object... args) {
        return words.text(key, args);
    }

    /**
     * Показывает кнопку. Недоступная кнопка не регистрируется для ввода.
     * @param box границы
     * @param caption надпись
     * @param style оформление
     * @param action команда
     */
    public void button(Rectangle box, String caption, Style style, Runnable action) {
        boolean enabled = style != Style.DISABLED;
        boolean active = style == Style.SELECTED;
        boolean hover = enabled && box.contains(mouse);
        pen.setColor(background(style, hover));
        pen.fillRoundRect(box.x, box.y, box.width, box.height, 8, 8);
        pen.setColor(active || hover ? GOLD : LINE);
        pen.drawRoundRect(box.x, box.y, box.width, box.height, 8, 8);
        pen.setColor(label(style));
        int size = box.height >= 45 ? 17 : 14;
        center(caption, box, new Font(Font.SANS_SERIF, active ? Font.BOLD : Font.PLAIN, size));
        if (enabled) {
            click(box, action);
        }
    }

    private Color label(Style style) {
        return switch (style) {
            case NORMAL -> IVORY;
            case SELECTED -> NIGHT;
            case DANGER -> Ink.CORAL;
            case DISABLED -> DIM;
        };
    }

    private Color background(Style style, boolean hover) {
        return switch (style) {
            case NORMAL -> hover ? new Color(0x31595B) : PANEL;
            case SELECTED -> hover ? IVORY : GOLD;
            case DANGER -> hover ? new Color(0x653736) : PANEL;
            case DISABLED -> NIGHT;
        };
    }

    /**
     * Регистрирует действие при нажатии и отпускании в одной области.
     * @param box границы
     * @param action действие
     */
    public void click(Rectangle box, Runnable action) {
        zones.add(new Zone(box, action, null, null, null));
    }

    /**
     * Передаёт координаты начиная с нажатия и до отпускания.
     * @param box область захвата
     * @param action обработчик в координатах экрана
     */
    public void drag(Rectangle box, Consumer<Point> action) {
        zones.add(new Zone(box, null, action, null, null));
    }

    /**
     * Обрабатывает точку отпускания кнопки без повторов при перетаскивании.
     * @param box границы области
     * @param action действие
     */
    public void tap(Rectangle box, Consumer<Point> action) {
        zones.add(new Zone(box, null, null, action, null));
    }

    /**
     * Различает щелчок и перетаскивание в одной области. Захват проверяется только при нажатии.
     * @param box границы области
     * @param allowed можно ли тянуть за начальную точку
     * @param shift сдвиг с предыдущего события в единицах разметки
     * @param select действие при обычном щелчке
     */
    public void surface(Rectangle box, Predicate<Point> allowed, BiConsumer<Integer, Integer> shift,
                        Consumer<Point> select) {
        zones.add(new Zone(box, null, null, select, new Pan(allowed, shift)));
    }

    /**
     * Центрирует подпись с учётом базовой линии и ширины шрифта.
     * @param caption подпись
     * @param area прямоугольник
     * @param font исходный шрифт
     */
    public void center(String caption, Rectangle area, Font font) {
        pen.setFont(font);
        int wide = pen.getFontMetrics().stringWidth(caption);
        if (wide > area.width - 10) {
            pen.setFont(font.deriveFont(Math.max(10f, font.getSize2D() * (area.width - 10) / wide)));
        }
        var metrics = pen.getFontMetrics();
        pen.drawString(caption, area.x + (area.width - metrics.stringWidth(caption)) / 2,
                area.y + (area.height + metrics.getAscent() - metrics.getDescent()) / 2);
    }

    void focus(int index) {
        var controls = zones.stream().filter(zone -> zone.click() != null).toList();
        if (!controls.isEmpty() && index >= 0) {
            var box = controls.get(index % controls.size()).area();
            pen.setStroke(new BasicStroke(2));
            pen.setColor(IVORY);
            pen.drawRoundRect(box.x - 3, box.y - 3, box.width + 6, box.height + 6, 10, 10);
        }
    }
}
