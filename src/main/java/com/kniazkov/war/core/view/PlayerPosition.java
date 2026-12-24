package com.kniazkov.war.core.view;

import java.util.Objects;

/**
 * Позиция, которую сеанс передаёт человеку или ИИ для принятия решения.
 * При подготовке команды или расчёта игрок берёт ключ из того же объекта, что и сведения о мире.
 *
 * @param key ключ версии позиции для этой стороны
 * @param inspection осмотр мира в этой версии с правами той же стороны
 */
public record PlayerPosition(PositionKey key, Inspection inspection) {
    /**
     * Проверяет, что ключ и осмотр принадлежат одной стороне.
     * @throws NullPointerException если отсутствует ключ или осмотр
     * @throws IllegalArgumentException если стороны различаются
     */
    public PlayerPosition {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(inspection, "inspection");
        if (key.observer() != inspection.observer()) {
            throw new IllegalArgumentException("Ключ и осмотр относятся к разным сторонам");
        }
    }
}
