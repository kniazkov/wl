package com.kniazkov.war.core.view;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import java.util.Objects;
import java.util.Optional;

/**
 * Доступный этап раунда. Сам ход и его цвет видны, служебные этапы другой стороны скрыты.
 * @param round номер текущего раунда
 * @param side обрабатываемая сторона или пустое значение на общем этапе
 * @param phase точный этап, если он доступен наблюдателю
 */
public record TurnView(int round, Optional<Side> side, Optional<TurnPhase> phase) {
    /** Проверяет наличие полей и совместимость раскрытого этапа с раундом и цветом. */
    public TurnView {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(phase, "phase");
        if (round < 1 || phase.isEmpty() && side.isEmpty()) {
            throw new IllegalArgumentException("Неверный этап раунда");
        }
        phase.ifPresent(value -> new TurnState(round, value, side));
    }

    /**
     * Отбирает этап на границе представления игрока. Например, наличие предложения о найме
     * нельзя узнать из чужого служебного этапа, даже если его цвет уже известен.
     * @param state текущий этап ядра
     * @param key наблюдатель или зритель
     * @return доступный этап без чужих обязательных окон
     */
    public static TurnView of(TurnState state, PositionKey key) {
        var side = state.side();
        boolean visible = side.isEmpty() || state.phase() == TurnPhase.ORDERS
                || !key.spectator() && side.orElseThrow() == key.observer()
                || state.phase().terminal();
        return new TurnView(state.round(), side, visible ? Optional.of(state.phase()) : Optional.empty());
    }

    /**
     * Сверяет фазу и цвет по тому же правилу, которым руководствуется движок.
     * @param observer сторона, для которой проверяется право отдавать приказы
     * @return истина, если это этап приказов именно этой стороны
     */
    public boolean canIssueOrders(Side observer) {
        return phase.map(value -> new TurnState(round, value, side).canIssueOrders(observer)).orElse(false);
    }
}
