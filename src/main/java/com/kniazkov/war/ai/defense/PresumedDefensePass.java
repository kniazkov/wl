package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.ferry.ArrivalPlan;
import com.kniazkov.war.ai.pass.Pass;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** P09 для условной расстановки, используя тот же расчёт сроков и общую проверку маршрутов. */
public enum PresumedDefensePass implements Pass<PresumedDefenseQuery, PresumedDefenseReport> {
    /** Чистый расчёт независимых вариантов. */
    INSTANCE;

    @Override
    public PresumedDefenseReport analyze(PresumedDefenseQuery query) {
        var forces = new DefenseForces(query.position(), query.owner());
        var routes = routes(query, forces);
        var options = options(query, forces, routes);
        var baseline = routes.variant(query.attacks(), List.of(), List.of()).orElseThrow();
        return new PresumedDefenseReport(query, new DefenseReport(baseline, options));
    }

    private static List<Reinforcement> options(PresumedDefenseQuery query, DefenseForces forces,
                                               DefenseRoutes routes) {
        var result = new ArrayList<Reinforcement>();
        int remaining = query.budget();
        for (var deadline : query.attacks()) {
            for (var reserve : query.reserves()) {
                if (!forces.valid(reserve) || reserve.origin().equals(deadline.castle())) {
                    result.add(rejected(reserve, deadline, Reinforcement.Status.IMPOSSIBLE));
                } else if (remaining == 0) {
                    result.add(rejected(reserve, deadline, Reinforcement.Status.OMITTED));
                } else {
                    remaining--;
                    routes.candidates(reserve, deadline).forEach(item -> result.add(normalize(item.option())));
                }
            }
        }
        return List.copyOf(result);
    }

    private static Reinforcement rejected(Reserve reserve, AttackDeadline deadline, Reinforcement.Status status) {
        return DefenseRoutes.rejected(reserve, deadline, status).option();
    }

    private static Reinforcement normalize(Reinforcement item) {
        return item.status() == Reinforcement.Status.UNREACHABLE
                ? rejected(item.reserve(), item.deadline(), Reinforcement.Status.UNKNOWN) : item;
    }

    /**
     * Перепроверяет выбранные пути на той же ветви и воспроизводит их на общей временной линии.
     * @param query актуальный запрос
     * @param report ранее рассчитанный отчёт
     * @param choices конкретные кандидаты отчёта
     * @return совместимый состав или причина отсутствия
     */
    public PresumedDefenseSelection variant(PresumedDefenseQuery query, PresumedDefenseReport report,
                                             List<Reinforcement> choices) {
        if (!query.equals(report.query()) || !report.equals(analyze(query))) {
            return rejected(PresumedDefenseSelection.Status.STALE);
        }
        var routes = routes(query, new DefenseForces(query.position(), query.owner()));
        var paths = new ArrayList<ArrivalPlan>();
        for (var choice : choices) {
            var status = status(report, choice);
            if (status != PresumedDefenseSelection.Status.READY) {
                return rejected(status);
            }
            var path = routes.candidates(choice.reserve(), choice.deadline()).stream()
                    .filter(item -> item.option().equals(choice)).findFirst().flatMap(DefenseRoutes.Candidate::path);
            if (path.isEmpty()) {
                return rejected(PresumedDefenseSelection.Status.STALE);
            }
            paths.add(path.orElseThrow());
        }
        return routes.variant(query.attacks(), choices, paths)
                .map(item -> new PresumedDefenseSelection(PresumedDefenseSelection.Status.READY, Optional.of(item)))
                .orElseGet(() -> rejected(PresumedDefenseSelection.Status.IMPOSSIBLE));
    }

    private static PresumedDefenseSelection.Status status(PresumedDefenseReport report, Reinforcement choice) {
        if (!report.report().options().contains(choice)) {
            return PresumedDefenseSelection.Status.STALE;
        }
        return switch (choice.status()) {
            case READY -> PresumedDefenseSelection.Status.READY;
            case UNKNOWN, UNREACHABLE -> PresumedDefenseSelection.Status.UNKNOWN;
            case OMITTED -> PresumedDefenseSelection.Status.OMITTED;
            case LATE, NO_SPACE, IMPOSSIBLE -> PresumedDefenseSelection.Status.IMPOSSIBLE;
        };
    }

    private static PresumedDefenseSelection rejected(PresumedDefenseSelection.Status status) {
        return new PresumedDefenseSelection(status, Optional.empty());
    }

    private static DefenseRoutes routes(PresumedDefenseQuery query, DefenseForces forces) {
        return new DefenseRoutes(forces, DefenseClock.from(query.position(), query.owner()));
    }
}
