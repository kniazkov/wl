package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.approach.ApproachStep;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.response.HabitPattern;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseStep;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strike.MaterialChanges;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Каноническая запись реально проверенного перемещения, а не имени навыка. */
final class MoveProposal {
    private MoveProposal() {
    }

    static ResponseProposal of(PresumedPosition before, PresumedMove move) {
        var target = move.steps().getLast().to();
        var origin = move.steps().getFirst().from();
        var detail = move.steps().stream().map(MoveProposal::step).collect(Collectors.joining(";"));
        var action = new ResponseStep(ResponseStep.Kind.MARCH, Optional.of(origin), target, move.resources(), detail);
        var outcome = new ResponseOutcome(BigDecimal.ONE, MaterialChanges.between(before, move.position()),
                ResponseOutcome.End.CONTINUES);
        var habit = new HabitPattern(HabitAction.MARCH, HabitContext.TRAVEL);
        return new ResponseProposal("MARCH:" + detail, new ResponsePlan(List.of(action)),
                new ResponseEvaluation.Outcomes(List.of(outcome)), Set.of(), Set.of(habit));
    }

    private static String step(ApproachStep step) {
        var points = step.remaining().keySet().stream().sorted(FighterRef.ORDER)
                .map(ref -> reference(ref) + "=" + step.remaining().get(ref)).collect(Collectors.joining(","));
        var path = step.path().stream().map(MoveProposal::cell).collect(Collectors.joining("/"));
        return step.action() + ":" + cell(step.from()) + ">" + cell(step.to()) + ":" + path + ":" + points;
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
