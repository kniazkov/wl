package com.kniazkov.war.ui.map.vector.mountain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Единственный мировой владелец фрагмента осыпи и исходные параметры макета.
 * @param x целочисленная мировая абсцисса в логических пикселях
 * @param y целочисленная мировая ордината в логических пикселях
 * @param radius радиус исходного фрагмента
 * @param light светлый вариант основной грани
 */
public record MountainScreeFragment(int x, int y, double radius, boolean light) {
    /** Нижняя граница радиуса макета. */
    public static final double MIN_RADIUS = .25;
    /** Верхняя граница радиуса макета. */
    public static final double MAX_RADIUS = 1.70;
    // Один физический пиксель при минимальном масштабе 25%; независимо от запроса.
    static final int AA = 4;

    /** Проверяет конечный исходный размер и запас целочисленных координат. */
    public MountainScreeFragment {
        if (!Double.isFinite(radius) || radius < MIN_RADIUS || radius > MAX_RADIUS) {
            throw new IllegalArgumentException("Недопустимый радиус осыпи");
        }
        Math.subtractExact(x, 8);
        Math.addExact(x, 8);
        Math.subtractExact(y, 8);
        Math.addExact(y, 8);
    }

    /**
     * Полная область всех трёх округлённых заливок. Штрих отсутствует;
     * максимальные выступы принадлежат тени справа и вершине сверху.
     * @return консервативная область с запасом сглаживания
     */
    public MountainScreeFootprint footprint() {
        return new MountainScreeFootprint((int) Math.floor(coordinate(x, -1)) - AA,
                (int) Math.floor(coordinate(y, -.95)) - AA,
                (int) Math.ceil(coordinate(x, 1.44)) + AA,
                (int) Math.ceil(coordinate(y, .52)) + AA);
    }

    double coordinate(int origin, double factor) {
        double value = origin + factor * radius;
        double scaled = value * 10;
        // toFixed(1) макета округляет точное двоичное значение. У границы
        // половины десятой умножение может само округлиться; только тогда
        // нужен точный десятичный переход, включая отрицательные координаты.
        if (scaled - Math.floor(scaled) == .5) {
            return new BigDecimal(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
        }
        return Math.round(scaled) / 10.0;
    }
}
