package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Позиция, которую сеанс передаёт человеку или ИИ для принятия решения.
 * При подготовке команды или расчёта игрок берёт ключ из того же объекта, что и сведения о мире.
 *
 * @param key ключ версии позиции для этой стороны
 * @param inspection осмотр мира в этой версии с правами той же стороны
 * @param turn доступный этап партии, включая номер раунда и действующую сторону
 * @param marches незаконченные переходы этой стороны по номерам приказов
 * @param sieges наблюдения этой стороны у чужих замков
 * @param observations открытые наблюдения этой стороны за соперниками
 * @param strengthHistory оценки начала раунда этого наблюдателя
 * @param pendingDecision открытое для этой стороны обязательное окно или сообщение
 */
public record PlayerPosition(PositionKey key, Inspection inspection, TurnView turn,
                             Optional<PendingDecision> pendingDecision, Map<Cell, Siege> sieges,
                             Map<Long, MarchStage> marches, Map<Observation, Integer> observations,
                             Map<Integer, RoundStrength> strengthHistory) {
    /**
     * Проверяет номер раунда, сторону и совместимость доступных действий.
     * @throws NullPointerException если отсутствует обязательное поле
     * @throws IllegalArgumentException если стороны различаются или одновременно
     *         доступны приказы и обязательное решение
     */
    public PlayerPosition {
        sieges = Map.copyOf(sieges);
        marches = Map.copyOf(marches);
        observations = Map.copyOf(observations);
        strengthHistory = Map.copyOf(strengthHistory);
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(inspection, "inspection");
        Objects.requireNonNull(pendingDecision, "pendingDecision");
        Objects.requireNonNull(turn, "turn");
        if (key.observer() != inspection.observer()) {
            throw new IllegalArgumentException("Ключ и осмотр относятся к разным сторонам");
        }
        observations.forEach((event, count) -> {
            if (key.spectator() || event.opponent() == key.observer() || event.round() > turn.round() || count < 1) {
                throw new IllegalArgumentException("Недоступное наблюдение");
            }
        });
        strengthHistory.forEach((round, value) -> {
            if (key.spectator() || round != value.round() || round > turn.round()
                    || !value.sides().containsKey(key.observer())) {
                throw new IllegalArgumentException("Недоступная оценка силы");
            }
        });
        if (!key.spectator() && turn.canIssueOrders(key.observer()) && pendingDecision.isPresent()) {
            throw new IllegalArgumentException("До закрытия обязательного окна нельзя отдавать приказы");
        }
    }

    /** {@return номер текущего раунда, начиная с единицы} */
    public int round() {
        return turn.round();
    }

    /** {@return ждёт ли игра приказов именно этой стороны} */
    public boolean canIssueOrders() {
        return !key.spectator() && turn.canIssueOrders(key.observer());
    }
}
