package com.kniazkov.war.core.view;

import java.util.Objects;
import java.util.Optional;

/**
 * Позиция, которую сеанс передаёт человеку или ИИ для принятия решения.
 * При подготовке команды или расчёта игрок берёт ключ из того же объекта, что и сведения о мире.
 *
 * @param key ключ версии позиции для этой стороны
 * @param inspection осмотр мира в этой версии с правами той же стороны
 * @param round номер текущего раунда, начиная с единицы
 * @param canIssueOrders ждёт ли игра приказов этой стороны в данной позиции
 * @param pendingDecision открытое для этой стороны обязательное окно подбора, найма или захваченного замка
 */
public record PlayerPosition(PositionKey key, Inspection inspection, int round, boolean canIssueOrders,
                             Optional<PendingDecision> pendingDecision) {
    /**
     * Проверяет номер раунда, сторону и совместимость доступных действий.
     * @throws NullPointerException если отсутствует обязательное поле
     * @throws IllegalArgumentException если стороны различаются, номер раунда меньше единицы
     *         или одновременно доступны приказы и обязательное решение
     */
    public PlayerPosition {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(inspection, "inspection");
        Objects.requireNonNull(pendingDecision, "pendingDecision");
        if (key.observer() != inspection.observer()) {
            throw new IllegalArgumentException("Ключ и осмотр относятся к разным сторонам");
        }
        if (round < 1) {
            throw new IllegalArgumentException("Недопустимый номер раунда " + round);
        }
        if (canIssueOrders && pendingDecision.isPresent()) {
            throw new IllegalArgumentException("До закрытия обязательного окна нельзя отдавать приказы");
        }
    }
}
