package com.kniazkov.war.core.view;

import java.util.Objects;

/**
 * Позиция, которую сеанс передаёт человеку или ИИ для принятия решения.
 * При подготовке команды или расчёта игрок берёт ключ из того же объекта, что и сведения о мире.
 *
 * @param key ключ версии позиции для этой стороны
 * @param inspection осмотр мира в этой версии с правами той же стороны
 * @param round номер текущего раунда, начиная с единицы
 * @param canIssueOrders ждёт ли игра приказов этой стороны в данной позиции
 */
public record PlayerPosition(PositionKey key, Inspection inspection, int round, boolean canIssueOrders) {
    /**
     * Проверяет номер раунда и принадлежность ключа и осмотра одной стороне.
     * @throws NullPointerException если отсутствует ключ или осмотр
     * @throws IllegalArgumentException если стороны различаются или номер раунда меньше единицы
     */
    public PlayerPosition {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(inspection, "inspection");
        if (key.observer() != inspection.observer()) {
            throw new IllegalArgumentException("Ключ и осмотр относятся к разным сторонам");
        }
        if (round < 1) {
            throw new IllegalArgumentException("Недопустимый номер раунда " + round);
        }
    }
}
