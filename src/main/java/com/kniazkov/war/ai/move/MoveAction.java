package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.composition.ActionBranch;
import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.composition.CashEffect;
import com.kniazkov.war.ai.composition.ResponseAction;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * Дескриптор обычного перемещения, повторно проверяемый в каждой общей ветви P14.
 * @param target место назначения
 * @param members выбранные бойцы
 */
public record MoveAction(Cell target, Set<FighterRef> members) implements ResponseAction {
    /** Фиксирует исходные ссылки. */
    public MoveAction {
        members = Set.copyOf(members);
    }

    @Override
    public ActionEvaluation evaluate(ActionContext context) {
        return outcome(context.position(), replay(context));
    }

    /**
     * Выполняет общую точную проверку, сохраняя проверенный маршрут для дополнительной классификации.
     * @param context текущая условная ветвь
     * @return переход или причина отсутствия
     */
    public MoveResult replay(ActionContext context) {
        var position = context.position();
        var origin = MovementSelection.origin(position, members, context.reserved());
        if (origin.isEmpty() || context.terminal()) {
            return MoveResult.rejected(ActionStatus.IMPOSSIBLE);
        }
        return TransportMovePass.INSTANCE.analyze(new MoveQuery(position, origin.orElseThrow(), members, target,
                context.reserved()));
    }

    /**
     * Формирует каноническое физическое действие из результата общего replay.
     * @param position положение до проверенного перехода
     * @param result результат replay
     * @return условный исход, включая все ресурсы
     */
    public static ActionEvaluation outcome(PresumedPosition position, MoveResult result) {
        if (result.move().isEmpty()) {
            return new ActionEvaluation.Rejected(result.status());
        }
        var move = result.move().orElseThrow();
        return new ActionEvaluation.Available(MoveProposal.of(position, move), List.of(
                new ActionBranch(move.position(), BigDecimal.ONE, move.resources(), CashEffect.NONE)));
    }
}
