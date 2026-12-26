package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.ferry.ArrivalPlan;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** P09: составы гарнизонов к конкретным ударам, с учётом порядка ходов и общей вместимости. */
public enum DefensePass implements Pass<DefenseQuery, DefenseReport> {
    /** Чистый расчёт, не совершает передвижений и не предсказывает исход боя. */
    INSTANCE;

    @Override
    public DefenseReport analyze(DefenseQuery query) {
        if (query.owner() == Owner.NEUTRAL) {
            return new DefenseReport(NeutralDefense.variant(query), List.of());
        }
        var routes = routes(query);
        var options = query.attacks().stream().flatMap(deadline -> query.reserves().stream()
                .flatMap(reserve -> routes.candidates(reserve, deadline).stream()))
                .map(DefenseRoutes.Candidate::option).toList();
        return new DefenseReport(variant(query, routes, List.of(), List.of()).orElseThrow(), options);
    }

    /**
     * Получает один вариант по выбранным независимым предложениям P09. Перепроверяет
     * все действия на общей проекции, поэтому один резерв или носитель не задействуется дважды.
     * @param query исходный запрос
     * @param choices конкретные предложения из отчёта
     * @return допустимый совместный состав на каждый срок либо отсутствие такого варианта
     */
    public Optional<DefenseVariant> variant(DefenseQuery query, List<Reinforcement> choices) {
        if (query.owner() == Owner.NEUTRAL) {
            return choices.isEmpty() ? Optional.of(NeutralDefense.variant(query)) : Optional.empty();
        }
        var routes = routes(query);
        var paths = new ArrayList<ArrivalPlan>();
        for (var choice : choices) {
            var path = selected(query, routes, choice);
            if (path.isEmpty()) {
                return Optional.empty();
            }
            paths.add(path.orElseThrow());
        }
        return variant(query, routes, choices, paths);
    }

    private static Optional<ArrivalPlan> selected(DefenseQuery query, DefenseRoutes routes, Reinforcement choice) {
        if (choice.status() != Reinforcement.Status.READY || !query.attacks().contains(choice.deadline())
                || !query.reserves().contains(choice.reserve())) {
            return Optional.empty();
        }
        return routes.candidates(choice.reserve(), choice.deadline()).stream()
                .filter(candidate -> candidate.option().equals(choice))
                .findFirst().flatMap(DefenseRoutes.Candidate::path);
    }

    private static DefenseRoutes routes(DefenseQuery query) {
        var owner = (Side) query.owner();
        return new DefenseRoutes(new DefenseForces(query.graph(), owner),
                DefenseClock.from(query.graph().turn(), owner));
    }

    private static Optional<DefenseVariant> variant(DefenseQuery query, DefenseRoutes routes,
                                                     List<Reinforcement> choices, List<ArrivalPlan> paths) {
        var garrisons = new ArrayList<Garrison>();
        for (var deadline : query.attacks()) {
            var garrison = routes.garrison(deadline, paths);
            if (garrison.isEmpty()) {
                return Optional.empty();
            }
            garrisons.add(garrison.orElseThrow());
        }
        return Optional.of(new DefenseVariant(choices, garrisons));
    }
}
