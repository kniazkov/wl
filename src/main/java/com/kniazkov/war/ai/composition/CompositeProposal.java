package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.response.HabitPattern;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseStep;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strike.MaterialChanges;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

/** Собирает один ответ из фактических условных действий, а не независимых средних оценок. */
final class CompositeProposal {
    private CompositeProposal() {
    }

    static ResponseProposal of(ActionContext initial, List<CompositeBranch> branches) {
        var required = new HashSet<Cell>();
        var habits = new HashSet<HabitPattern>();
        var steps = new ArrayList<ResponseStep>();
        int count = branches.stream().mapToInt(branch -> branch.executed().size()).max().orElseThrow();
        for (int index = 0; index < count; index++) {
            var at = index;
            var applicable = branches.stream().filter(branch -> branch.executed().size() > at).toList();
            applicable.forEach(branch -> {
                var proposal = branch.executed().get(at).proposal();
                required.addAll(proposal.requiredTargets());
                habits.addAll(proposal.habits());
            });
            steps.add(step(initial, applicable, index));
        }
        var details = steps.stream().map(ResponseStep::detail).collect(Collectors.joining(";"));
        return new ResponseProposal("joint:" + ContextSignature.hash(details), new ResponsePlan(steps),
                new ResponseEvaluation.Outcomes(branches.stream().map(branch -> value(initial, branch)).toList()),
                required, habits);
    }

    private static ResponseStep step(ActionContext initial, List<CompositeBranch> branches, int index) {
        var first = branches.getFirst().executed().get(index).proposal().plan().steps().getFirst();
        var members = new HashSet<FighterRef>();
        var conditions = new HashSet<String>();
        for (var branch : branches) {
            var action = branch.executed().get(index).proposal();
            var actual = action.plan().steps().getFirst();
            if (!actual.target().equals(first.target()) || actual.kind() != first.kind()) {
                throw new IllegalArgumentException("Один дескриптор должен сохранять вид и цель действия");
            }
            members.addAll(actual.members());
            var before = index == 0 ? initial : branch.executed().get(index - 1).after();
            conditions.add(ContextSignature.of(before) + ">" + ContextSignature.plan(action.plan()));
        }
        var detail = "joint:" + ContextSignature.hash(conditions.stream().sorted().collect(Collectors.joining(";")));
        var origins = branches.stream().map(branch -> branch.executed().get(index).proposal().plan().steps()
                .getFirst().origin()).collect(Collectors.toUnmodifiableSet());
        return new ResponseStep(first.kind(), origins.size() == 1 ? first.origin() : java.util.Optional.empty(),
                first.target(), members, detail);
    }

    private static ResponseOutcome value(ActionContext initial, CompositeBranch branch) {
        var after = branch.context();
        var changes = new EnumMap<Side, Double>(Side.class);
        changes.putAll(MaterialChanges.between(initial.position(), after.position()));
        var cash = Math.subtractExact(after.budget().change(), initial.budget().change());
        changes.merge(initial.position().actor(), cash / 100.0, Double::sum);
        var end = !after.position().active().contains(initial.position().actor()) ? ResponseOutcome.End.LOSES
                : after.terminal() ? ResponseOutcome.End.WINS : ResponseOutcome.End.CONTINUES;
        return new ResponseOutcome(branch.probability(), changes, end);
    }
}
