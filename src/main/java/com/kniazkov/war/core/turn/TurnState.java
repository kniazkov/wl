package com.kniazkov.war.core.turn;

import com.kniazkov.war.core.side.Side;
import java.util.Objects;
import java.util.Optional;

/**
 * Место продолжения партии. Все предыдущие действия уже учтены в позиции.
 *
 * @param round номер раунда с единицы
 * @param phase первое незавершённое действие
 * @param side обрабатываемая сторона или пустое значение для общего этапа
 */
public record TurnState(int round, TurnPhase phase, Optional<Side> side) {
    /** Первый раунд, в котором возможен платный наём рыцаря. */
    public static final int FIRST_RECRUITMENT_ROUND = 5;

    /**
     * Проверяет допустимость этапа и наличие стороны.
     * @throws IllegalArgumentException если раунд, этап и наличие цвета несовместимы
     */
    public TurnState {
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(side, "side");
        boolean recruitment = switch (phase) {
            case RECRUITMENT, RECRUITMENT_DECISION, RECRUITMENT_ARRIVALS -> true;
            default -> false;
        };
        if (round < 1 || recruitment && round < FIRST_RECRUITMENT_ROUND) {
            throw new IllegalArgumentException("Недопустимый раунд " + round + " для этапа " + phase);
        }
        if (phase.bySide() != side.isPresent()) {
            throw new IllegalArgumentException("Неверно указана сторона для этапа " + phase);
        }
    }

    /**
     * Пока игра ждёт обязательного решения, даже активная сторона не может отдавать приказы.
     * @param player сторона, для которой проверяется право
     * @return true, если ядро принимает приказы этой стороны
     */
    public boolean canIssueOrders(Side player) {
        Objects.requireNonNull(player, "player");
        return phase == TurnPhase.ORDERS && side.orElseThrow() == player;
    }

    /**
     * Выбирает этап одной стороны.
     * @param round номер раунда
     * @param phase этап, требующий цвета
     * @param side сторона, чьё действие ожидается
     * @return место продолжения партии
     */
    public static TurnState forSide(int round, TurnPhase phase, Side side) {
        return new TurnState(round, phase, Optional.of(side));
    }

    /**
     * Выбирает общий этап.
     * @param round номер раунда
     * @param phase этап без привязки к цвету
     * @return место продолжения партии
     */
    public static TurnState global(int round, TurnPhase phase) {
        return new TurnState(round, phase, Optional.empty());
    }
}
