package com.kniazkov.war.ai.strike;

import com.kniazkov.war.ai.approach.ApproachStep;
import com.kniazkov.war.ai.approach.PresumedApproach;
import com.kniazkov.war.ai.response.HabitPattern;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseStep;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Канонический ответ на основе проверенной последовательности, независимо от имени навыка P14. */
final class StrikeProposal {
    private StrikeProposal() {
    }

    static ResponseProposal of(PresumedApproach approach, List<StrikeBranch> branches) {
        var target = approach.battle().target();
        boolean castle = target.walls().isPresent();
        var members = new HashSet<>(approach.carriers());
        approach.steps().forEach(step -> members.addAll(step.remaining().keySet()));
        // Одна основная цель и одна привычка удара. Подход сохраняем в параметрах, а не
        // объявляем каждый шаг самостоятельной альтернативой или дополнительным нападением.
        var detail = approach.steps().stream().map(StrikeProposal::step).collect(Collectors.joining(";"))
                + ":carriers=" + refs(approach.carriers());
        var kind = castle ? ResponseStep.Kind.ASSAULT : ResponseStep.Kind.ATTACK;
        var origin = approach.steps().getLast().from();
        var action = new ResponseStep(kind, Optional.of(origin), target.cell(), members, detail);
        var habit = castle ? new HabitPattern(HabitAction.ASSAULT, HabitContext.CASTLE)
                : new HabitPattern(HabitAction.ATTACK, HabitContext.FIELD);
        var required = castle && (target.lastCastle() || target.owner() == approach.position().observer())
                ? Set.of(target.cell()) : Set.<Cell>of();
        var key = kind.name() + ":" + cell(target.cell()) + ":" + detail;
        return new ResponseProposal(key, new ResponsePlan(List.of(action)),
                new ResponseEvaluation.Outcomes(branches.stream().map(StrikeBranch::value).toList()),
                required, Set.of(habit));
    }

    private static String step(ApproachStep step) {
        var points = step.remaining().keySet().stream().sorted(FighterRef.ORDER)
                .map(ref -> reference(ref) + "=" + step.remaining().get(ref)).collect(Collectors.joining(","));
        var path = step.path().stream().map(StrikeProposal::cell).collect(Collectors.joining("/"));
        return step.action() + ":" + cell(step.from()) + ">" + cell(step.to()) + ":" + path + ":" + points;
    }

    private static String refs(Set<FighterRef> refs) {
        return refs.stream().sorted(FighterRef.ORDER).map(StrikeProposal::reference).collect(Collectors.joining(","));
    }

    private static String reference(FighterRef ref) {
        return switch (ref) {
            case FighterRef.Own own -> "own:" + own.id().value();
            case FighterRef.Visible visible -> "visible:" + cell(visible.cell()) + ":" + visible.slot()
                    + ":" + visible.type().code();
        };
    }

    private static String cell(Cell cell) {
        return cell.x() + "," + cell.y();
    }
}
