package com.kniazkov.war.ui.desk;

import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** Общая палитра и шрифты игрового окна. */
public final class Ink {
    /** Тёмный фон. */
    public static final Color NIGHT = new Color(0x142F34);
    /** Фон панели. */
    public static final Color PANEL = new Color(0x1D4144);
    /** Основная надпись. */
    public static final Color IVORY = new Color(0xFFF3D7);
    /** Неакцентная надпись. */
    public static final Color MUTED = new Color(0xBDCFC5);
    /** Метка раздела. */
    public static final Color GOLD = new Color(0xF0C67B);
    /** Граница. */
    public static final Color LINE = new Color(0x466365);
    /** Неактивный элемент. */
    public static final Color DIM = new Color(0x819995);
    /** Важное сообщение. */
    public static final Color CORAL = new Color(0xFFA78A);

    private Ink() {
    }

    /**
     * Назначает краску флага с отдельным оттенком для нейтральных владений.
     * @param owner владелец
     * @return цвет флага
     */
    public static Color flag(Owner owner) {
        if (!(owner instanceof Side side)) {
            return new Color(0x909997);
        }
        return new Color(rgb(side));
    }

    private static int rgb(Side side) {
        return switch (side) {
            case RED -> 0xDF423C;
            case ORANGE -> 0xF28B2D;
            case YELLOW -> 0xF4D84A;
            case GREEN -> 0x4CA05E;
            case CYAN -> 0x50CDE3;
            case BLUE -> 0x416ADC;
            case VIOLET -> 0xA069CA;
            case BLACK -> 0x1A1721;
        };
    }

    /**
     * Настраивает сглаживание графики и надписей.
     * @param g текущий контекст
     */
    public static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    /**
     * Выводит надпись по базовой линии.
     * @param g контекст
     * @param value надпись
     * @param x начало строки
     * @param y базовая линия
     * @param size размер
     * @param color цвет
     */
    public static void label(Graphics2D g, String value, int x, int y, int size, Color color) {
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, size));
        g.setColor(color);
        g.drawString(value, x, y);
    }
}
