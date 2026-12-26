package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.ferry.ArrivalPass;
import com.kniazkov.war.ai.ferry.ArrivalQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.ai.pass.Pass;
import java.util.Collection;
import java.util.Optional;
import java.util.stream.Collectors;

/** P14: после прямого пути пробует перевозки P04–P07, проверяя реальные приказы текущего хода. */
public enum TransportMovePass implements Pass<MoveQuery, MoveResult> {
    /** Не изменяет исходную расстановку. */
    INSTANCE;

    @Override
    public MoveResult analyze(MoveQuery query) {
        var direct = DirectMovePass.INSTANCE.analyze(query);
        if (direct.status() != ActionStatus.UNKNOWN || !transportPresent(query)) {
            return direct;
        }
        var position = query.position();
        var members = query.members().stream().map(ref -> position.roster().local(ref).orElseThrow())
                .collect(Collectors.toUnmodifiableSet());
        var excluded = query.excluded().stream().map(position.roster()::local).flatMap(Optional::stream)
                .collect(Collectors.toUnmodifiableSet());
        var arrival = new ArrivalQuery(position.inspection(), position.site(query.origin()), members,
                position.site(query.target()), Moment.CURRENT, excluded);
        return ArrivalPass.INSTANCE.analyze(arrival).stream().filter(plan -> plan.round() == 0)
                .map(plan -> TransportReplay.apply(query, plan)).flatMap(Optional::stream).findFirst()
                .map(MoveResult::available).orElseGet(() -> MoveResult.rejected(ActionStatus.UNKNOWN));
    }

    private static boolean transportPresent(MoveQuery query) {
        var position = query.position();
        boolean knight = query.members().stream().map(position.roster()::fighter).flatMap(Optional::stream)
                .anyMatch(fighter -> fighter.model().type().canCarryBonuses());
        return position.roster().stacks().values().stream().flatMap(Collection::stream)
                .filter(fighter -> fighter.model().owner() == position.actor()
                        && !query.excluded().contains(fighter.reference()))
                .anyMatch(fighter -> !fighter.model().type().canJoinGarrison()
                        || knight && fighter.model().type().canFly());
    }
}
