package com.kniazkov.war.core.map;

import java.util.Objects;

/**
 * Общедоступное описание неподвижного объекта. У всех клеток замка оно одно.
 * После размещения {@link #origin()} служит постоянным идентификатором объекта в пределах партии.
 *
 * @param type вид объекта
 * @param origin верхняя левая клетка объекта, для одиночного объекта — его единственная клетка
 */
public record MapObject(Type type, Cell origin) {
    /**
     * Проверяет данные, необходимые для размещения.
     *
     * @throws NullPointerException если не указан вид объекта или его положение
     */
    public MapObject {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(origin, "origin");
    }

    /**
     * Вид объекта определяет размер занимаемого им квадрата.
     */
    public enum Type {
        /** Замок. */
        CASTLE(2),
        /** Руины. */
        RUINS(1),
        /** Храм. */
        TEMPLE(1),
        /** Библиотека. */
        LIBRARY(1);

        private final int size;

        Type(int size) {
            this.size = size;
        }

        /**
         * Возвращает размер объекта на карте.
         *
         * @return длина стороны в клетках
         */
        public int size() {
            return size;
        }
    }
}
