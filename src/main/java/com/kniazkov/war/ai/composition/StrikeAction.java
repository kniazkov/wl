package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strike.SingleStrikePass;
import com.kniazkov.war.core.map.Cell;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;

/**
 * Дескриптор независимого одиночного удара.
 * @param target одна вражеская цель
 * @param members выбранные бойцы
 */
public record StrikeAction(Cell target, Set<FighterRef> members) implements ResponseAction {
    /** Фиксирует ссылки исходного наблюдателя. */
    public StrikeAction {
        members = Set.copyOf(members);
    }

    @Override
    public ActionEvaluation evaluate(ActionContext context) {
        var origin = origin(context);
        if (origin.isEmpty()) {
            return new ActionEvaluation.Rejected(ActionStatus.IMPOSSIBLE);
        }
        var strike = SingleStrikePass.INSTANCE.analyze(new ApproachQuery(context.position(), origin.orElseThrow(),
                members, target, context.reserved()));
        if (strike.isEmpty()) {
            return new ActionEvaluation.Rejected(ActionStatus.IMPOSSIBLE);
        }
        var result = strike.orElseThrow();
        var used = result.proposal().plan().steps().getFirst().members();
        var branches = result.branches().stream().map(branch -> new ActionBranch(branch.position(),
                branch.value().probability(), used, CashEffect.NONE)).toList();
        return new ActionEvaluation.Available(result.proposal(), branches);
    }

    private Optional<Cell> origin(ActionContext context) {
        if (members.isEmpty() || !Collections.disjoint(context.reserved(), members)) {
            return Optional.empty();
        }
        var fighters = members.stream().map(context.position().roster()::fighter).flatMap(Optional::stream).toList();
        if (fighters.size() != members.size()) {
            return Optional.empty();
        }
        var cell = fighters.getFirst().cell();
        return fighters.stream().allMatch(fighter -> fighter.cell().equals(cell))
                ? Optional.of(cell) : Optional.empty();
    }
}
