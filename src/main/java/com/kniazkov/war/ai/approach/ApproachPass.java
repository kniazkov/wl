package com.kniazkov.war.ai.approach;

import com.kniazkov.war.ai.ferry.AssaultPass;
import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** P14: ищет подход к одному удару только с остатками текущего модельного хода. */
public enum ApproachPass implements Pass<ApproachQuery, Optional<PresumedApproach>> {
    /** Не исполняет боевую ветвь и не вызывает прогноз других сторон. */
    INSTANCE;

    @Override
    public Optional<PresumedApproach> analyze(ApproachQuery query) {
        var position = query.position();
        if (!valid(query)) {
            return Optional.empty();
        }
        var ids = locals(position, query.members());
        var excluded = locals(position, query.excluded());
        var plans = AssaultPass.INSTANCE.analyze(new AssaultQuery(position.inspection(), query.origin(), ids,
                query.target(), AssaultQuery.Moment.CURRENT, excluded));
        return Stream.of(plans.direct(), plans.sea(), plans.knight()).flatMap(Optional::stream)
                .filter(plan -> plan.round() == 0)
                .map(plan -> new ApproachReplay(query, excluded).replay(plan)).flatMap(Optional::stream).findFirst();
    }

    private static boolean valid(ApproachQuery query) {
        var position = query.position();
        return position.active().contains(position.actor()) && position.map().contains(query.origin())
                && position.map().contains(query.target()) && !query.members().isEmpty()
                && query.members().stream().allMatch(ref -> position.roster().fighter(ref)
                .filter(fighter -> fighter.model().owner() == position.actor()
                        && fighter.cell().equals(position.site(query.origin()))).isPresent())
                && query.members().stream().noneMatch(query.excluded()::contains);
    }

    private static Set<UnitId> locals(PresumedPosition position, Set<FighterRef> refs) {
        return refs.stream().map(position.roster()::local).flatMap(Optional::stream)
                .collect(Collectors.toUnmodifiableSet());
    }
}
