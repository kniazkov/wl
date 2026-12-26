package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.composition.ActionStatus;
import java.util.Optional;

/**
 * Результат проверки пути без атаки и исследовательского действия.
 * @param status известная доступность
 * @param move полностью проверенный переход, только при доступности
 */
public record MoveResult(ActionStatus status, Optional<PresumedMove> move) {
    /** Не подменяет неизвестный или неполный путь успешным. */
    public MoveResult {
        if ((status == ActionStatus.AVAILABLE) != move.isPresent()) {
            throw new IllegalArgumentException("Несогласованный результат перемещения");
        }
    }

    static MoveResult rejected(ActionStatus status) {
        return new MoveResult(status, Optional.empty());
    }

    static MoveResult available(PresumedMove move) {
        return new MoveResult(ActionStatus.AVAILABLE, Optional.of(move));
    }
}
