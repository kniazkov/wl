package com.kniazkov.war.ai.graph;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.MarchStage;
import com.kniazkov.war.core.view.PendingDecision;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.core.view.Siege;
import com.kniazkov.war.core.view.TurnView;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.Map;
import java.util.Optional;

/**
 * Неизменяемая версия графа сведений одного наблюдателя (проход P01).
 * Ключ задаёт источник всех фактов: сеанс, версию и сторону. Общая география
 * разделяется между версиями; исходная позиция сеанса в графе не сохраняется.
 */
public final class PositionGraph {
    private final PositionKey key;
    private final PositionFacts facts;
    private final TurnView turn;
    private final Optional<PendingDecision> pendingDecision;
    private final Map<Cell, Siege> sieges;
    private final Map<Long, MarchStage> marches;
    private final Map<Observation, Integer> observations;
    private final Map<Integer, RoundStrength> strengthHistory;

    /**
     * Отделяет факты позиции от исходного осмотра, не создавая новую позицию сеанса.
     * @param position положение партии, включая этап и доступную память стороны
     */
    public PositionGraph(PlayerPosition position) {
        key = position.key();
        facts = PositionFacts.capture(position.inspection());
        turn = position.turn();
        pendingDecision = position.pendingDecision();
        sieges = Map.copyOf(position.sieges());
        marches = Map.copyOf(position.marches());
        observations = Map.copyOf(position.observations());
        strengthHistory = Map.copyOf(position.strengthHistory());
    }

    /** {@return ключ исходной позиции, для которой собраны факты} */
    public PositionKey key() {
        return key;
    }

    /** {@return сохранённые факты, равные по значению при одинаковых наблюдениях на одной карте} */
    public Inspection facts() {
        return facts;
    }

    /** {@return доступный этап раунда} */
    public TurnView turn() {
        return turn;
    }

    /** {@return текущий раунд} */
    public int round() {
        return turn.round();
    }

    /** {@return ждёт ли партия приказов этой стороны} */
    public boolean canIssueOrders() {
        return !key.spectator() && turn.canIssueOrders(key.observer());
    }

    /** {@return обязательное решение стороны, если оно есть} */
    public Optional<PendingDecision> pendingDecision() {
        return pendingDecision;
    }

    /** {@return сохранённые наблюдения у чужих замков} */
    public Map<Cell, Siege> sieges() {
        return sieges;
    }

    /** {@return сохранённые наблюдения только этой стороны за соперниками} */
    public Map<Observation, Integer> observations() {
        return observations;
    }

    /** {@return подтверждённые оценки начала раундов этого наблюдателя} */
    public Map<Integer, RoundStrength> strengthHistory() {
        return strengthHistory;
    }

    /** {@return сохранённые незаконченные переходы стороны} */
    public Map<Long, MarchStage> marches() {
        return marches;
    }
}
