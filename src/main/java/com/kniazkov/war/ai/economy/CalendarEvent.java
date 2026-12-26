package com.kniazkov.war.ai.economy;

import java.util.Objects;

/**
 * Однократное событие календаря. Повтор одного и того же ключа не даёт повторной оплаты.
 * @param id уникальный ключ
 * @param moment срок
 * @param action изменение этой ветви
 */
public record CalendarEvent(String id, CalendarMoment moment, CalendarAction action) {
    /** Проверяет наличие ключа и события. */
    public CalendarEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(moment, "moment");
        Objects.requireNonNull(action, "action");
        if (id.isBlank()) {
            throw new IllegalArgumentException("Нужен ключ события");
        }
    }
}
