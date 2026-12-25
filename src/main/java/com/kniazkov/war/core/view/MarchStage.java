package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import java.util.List;
import java.util.Objects;

/**
 * Уже начатый переход отряда к объекту. Срок относится к последнему направлению.
 * @param began раунд первого фактически сделанного шага к текущей цели
 * @param deadline первоначальный раунд прибытия с оплатой последнего действия
 * @param legs выходы к новым целям за время непрерывного движения одним составом
 */
public record MarchStage(int began, int deadline, List<Leg> legs) {
    /** Максимум записей одного отряда в позиции. */
    public static final int LIMIT = 256 * 256;

    /**
     * Проверяет даты и последовательность смены направления.
     * @throws IllegalArgumentException если нет начатого этапа или даты противоречат друг другу
     */
    public MarchStage {
        legs = List.copyOf(legs);
        if (began < 1 || deadline < began || legs.isEmpty() || legs.size() > LIMIT) {
            throw new IllegalArgumentException("Недопустимый этап похода");
        }
        for (int i = 1; i < legs.size(); i++) {
            if (legs.get(i - 1).target().equals(legs.get(i).target())) {
                throw new IllegalArgumentException("Пересчёт пути к той же цели не начинает новый этап");
            }
        }
    }

    /** {@return объект, к которому отряд действительно начал движение} */
    public Cell target() {
        return legs.getLast().target();
    }

    /**
     * Пункт смены направления и назначенная там цель.
     * @param origin исходная клетка отряда или начало замка
     * @param target объект назначения
     */
    public record Leg(Cell origin, Cell target) {
        /**
         * Проверяет, что было куда идти.
         * @throws IllegalArgumentException если отряд уже у цели
         */
        public Leg {
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(target, "target");
            if (origin.equals(target)) {
                throw new IllegalArgumentException("Пустой переход");
            }
        }
    }
}
