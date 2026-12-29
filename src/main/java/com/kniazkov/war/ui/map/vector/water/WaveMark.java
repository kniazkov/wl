package com.kniazkov.war.ui.map.vector.water;

import java.awt.geom.Path2D;

/**
 * Один гребень: относительные команды SVG, независимо округлённые до десятых.
 * @param band цветовая группа
 * @param x начало по горизонтали
 * @param y начало по вертикали
 * @param qx горизонтальная координата управляющей точки
 * @param qy вертикальная координата управляющей точки
 * @param dx горизонтальное смещение конца кривой
 * @param dy вертикальное смещение конца кривой
 * @param lx горизонтальное смещение последней вершины
 * @param ly вертикальное смещение последней вершины
 */
public record WaveMark(WaveBand band, int x, int y, int qx, int qy, int dx, int dy, int lx, int ly) {
    /**
     * Образует исходную форму ветрового гребня до ориентации по руслу.
     * @param band цветовая группа
     * @param x мировая абсцисса начала
     * @param y мировая ордината начала
     * @param length длина
     * @param height высота
     * @param slope наклон
     * @return квантованная фигура
     */
    public static WaveMark of(WaveBand band, double x, double y, double length, double height, double slope) {
        return new WaveMark(band, tenth(x), tenth(y), tenth(length * .48), tenth(-height + slope * .55),
                tenth(length), tenth(slope), tenth(-length * .63), tenth(height * .45 - slope * .6));
    }

    private static int tenth(double value) {
        return Math.toIntExact(Math.round(value * 10));
    }

    void append(Path2D.Float path) {
        // q и l были относительными командами: округлённые координаты
        // складываются, а не пересчитываются из исходного double.
        path.moveTo(x / 10.0, y / 10.0);
        path.quadTo((x + qx) / 10.0, (y + qy) / 10.0, (x + dx) / 10.0, (y + dy) / 10.0);
        path.lineTo((x + dx + lx) / 10.0, (y + dy + ly) / 10.0);
        path.closePath();
    }

    WaveFootprint footprint() {
        return new WaveFootprint(WaveFootprint.lower(x, x + qx, x + dx, x + dx + lx),
                WaveFootprint.lower(y, y + qy, y + dy, y + dy + ly),
                WaveFootprint.upper(x, x + qx, x + dx, x + dx + lx),
                WaveFootprint.upper(y, y + qy, y + dy, y + dy + ly));
    }
}
