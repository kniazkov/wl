package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.composition.ActionBranch;
import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.composition.CashEffect;
import com.kniazkov.war.ai.composition.ResponseAction;
import com.kniazkov.war.ai.strength.FighterRef;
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
        var position = context.position();
        var origin = MovementSelection.origin(position, members, context.reserved());
        if (origin.isEmpty() || context.terminal()) {
            return new ActionEvaluation.Rejected(ActionStatus.IMPOSSIBLE);
        }
        var result = TransportMovePass.INSTANCE.analyze(new MoveQuery(position, origin.orElseThrow(), members, target,
                context.reserved()));
        if (result.move().isEmpty()) {
            return new ActionEvaluation.Rejected(result.status());
        }
        var move = result.move().orElseThrow();
        return new ActionEvaluation.Available(MoveProposal.of(position, move), List.of(
                new ActionBranch(move.position(), BigDecimal.ONE, move.resources(), CashEffect.NONE)));
    }
}
