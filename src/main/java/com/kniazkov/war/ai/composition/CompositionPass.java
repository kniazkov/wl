package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.pass.Pass;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** Проверяет совместимость последовательных независимых действий через общую условную расстановку. */
public enum CompositionPass implements Pass<CompositionQuery, CompositionResult> {
    /** Не вызывает стратегический выбор, только проверяет заданный порядок. */
    INSTANCE;

    @Override
    public CompositionResult analyze(CompositionQuery query) {
        var current = List.of(new CompositeBranch(query.initial(), BigDecimal.ONE, List.of(),
                CompositeBranch.Stop.NONE));
        for (var action : query.actions()) {
            current = merge(current.stream().flatMap(branch -> advance(branch, action).stream()).toList());
        }
        boolean complete = current.stream().anyMatch(branch -> branch.executed().size() == query.actions().size());
        var status = complete ? ActionStatus.AVAILABLE : current.stream()
                .anyMatch(branch -> branch.stop() == CompositeBranch.Stop.UNKNOWN)
                ? ActionStatus.UNKNOWN : ActionStatus.IMPOSSIBLE;
        return new CompositionResult(status, current,
                complete ? Optional.of(CompositeProposal.of(query.initial(), current)) : Optional.empty());
    }

    private static List<CompositeBranch> merge(List<CompositeBranch> branches) {
        var masses = new LinkedHashMap<Trace, BigDecimal>();
        for (var branch : branches) {
            masses.merge(new Trace(branch.context(), branch.executed(), branch.stop()), branch.probability(),
                    BigDecimal::add);
        }
        return masses.entrySet().stream().map(entry -> new CompositeBranch(entry.getKey().context(), entry.getValue(),
                entry.getKey().executed(), entry.getKey().stop()))
                .sorted(Comparator.comparing(CompositionPass::signature)).toList();
    }

    private static String signature(CompositeBranch branch) {
        var history = branch.executed().stream().map(action -> ContextSignature.plan(action.proposal().plan())
                + ":" + ContextSignature.of(action.after())).collect(Collectors.joining(";"));
        return history + ":" + ContextSignature.of(branch.context()) + ":" + branch.stop();
    }

    private record Trace(ActionContext context, List<ExecutedAction> executed, CompositeBranch.Stop stop) {
    }

    private static List<CompositeBranch> advance(CompositeBranch branch, ResponseAction action) {
        if (branch.stop() != CompositeBranch.Stop.NONE) {
            return List.of(branch);
        }
        if (branch.context().terminal()) {
            return List.of(stop(branch, CompositeBranch.Stop.TERMINAL));
        }
        var evaluated = action.evaluate(branch.context());
        if (evaluated instanceof ActionEvaluation.Rejected rejected) {
            return List.of(reject(branch, rejected.status()));
        }
        var available = (ActionEvaluation.Available) evaluated;
        // До выполнения проверяем ВСЕ возможные непосредственные исходы. Иначе условно
        // недоступная покупка или конфликт ресурсов потеряли бы часть массы успешного действия.
        var failure = available.branches().stream().map(branch.context()::check)
                .filter(status -> status != ActionStatus.AVAILABLE).min(Comparator.naturalOrder());
        return failure.isPresent() ? List.of(reject(branch, failure.orElseThrow()))
                : available.branches().stream().map(next -> apply(branch, available, next)).toList();
    }

    private static CompositeBranch apply(CompositeBranch branch, ActionEvaluation.Available available,
                                         ActionBranch transition) {
        var context = branch.context().apply(transition);
        var executed = new ArrayList<>(branch.executed());
        executed.add(new ExecutedAction(available.proposal(), context));
        var stop = context.terminal() ? CompositeBranch.Stop.TERMINAL : CompositeBranch.Stop.NONE;
        return new CompositeBranch(context, branch.probability().multiply(transition.probability()), executed, stop);
    }

    private static CompositeBranch reject(CompositeBranch branch, ActionStatus status) {
        return stop(branch, status == ActionStatus.UNKNOWN ? CompositeBranch.Stop.UNKNOWN
                : CompositeBranch.Stop.IMPOSSIBLE);
    }

    private static CompositeBranch stop(CompositeBranch branch, CompositeBranch.Stop stop) {
        return new CompositeBranch(branch.context(), branch.probability(), branch.executed(), stop);
    }
}
