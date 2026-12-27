package com.kniazkov.war.ui.desk;

import java.awt.Point;
import java.util.Optional;

/** Содержимое экрана. Все вызовы выполняются в потоке событий Swing. */
@FunctionalInterface
public interface Page {
    /**
     * Рисует экран и одновременно задаёт активные области.
     * @param sheet текущая разметка
     */
    void draw(Sheet sheet);

    /**
     * Передаёт странице запрос перерисовки, не сбрасывающий нажатия или текущий ввод.
     * @param repaint запрос нового кадра окна
     */
    default void repaintWith(Runnable repaint) {
    }

    /**
     * Временно показывает сведения под указателем до отпускания правой кнопки.
     * @param point координаты нажатия или пустое значение при отпускании
     */
    default void inspect(Optional<Point> point) {
    }

    /** Действие Esc, если экран разрешает вернуться. */
    default void back() {
    }

    /**
     * Прокручивает список под указателем.
     * @param x горизонтальная координата
     * @param y вертикальная координата
     * @param steps число шагов
     */
    default void wheel(int x, int y, int steps) {
    }

    /**
     * Обрабатывает специальные клавиши экрана.
     * @param code код клавиши
     */
    default void key(int code) {
    }
}
