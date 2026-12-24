package com.kniazkov.war.engine.visibility;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.PendingDecision;
import com.kniazkov.war.engine.turn.GameState;
import java.util.Optional;

/** Выбирает сведения для текущего обязательного окна с учётом этапа и стороны. */
public enum DecisionVisibility {
    /** Общий отбор для человека и ИИ без хранения состояния партии. */
    INSTANCE;

    /**
     * Использует уже принятые ядром решения о месте подбора, условиях найма и захвате замка.
     * @param game позиция, для которой готовится представление
     * @param observer получатель позиции
     * @return одно открытое окно или пустой результат, если оно не относится к получателю
     */
    public Optional<PendingDecision> forPlayer(GameState game, Side observer) {
        var turn = game.turn();
        if (turn.side().filter(observer::equals).isEmpty()) {
            return Optional.empty();
        }
        return switch (turn.phase()) {
            case PICKUP -> Optional.of(game.pickups().view(observer).orElseThrow());
            case RECRUITMENT_DECISION, RECRUITMENT_ARRIVALS ->
                    Optional.of(game.recruitment().view(observer).orElseThrow());
            case CASTLE_PRODUCTION -> Optional.of(game.castleProduction().view(observer).orElseThrow());
            default -> Optional.empty();
        };
    }
}
