package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.rules.movement.MovementAllowance;
import java.math.BigInteger;
import java.util.ArrayList;

/** Поиск серий по одной цели с отдельным учётом нерассмотренных расписаний. */
final class SeriesTargetSearch {
    private final OffensiveTarget target;
    private final SeriesSchedules schedules;
    private final ArrayList<SeriesAttempt> attempts = new ArrayList<>();
    private final BigInteger total;
    private final boolean longer;

    SeriesTargetSearch(TargetStrikes strikes, OffensiveCatalog catalog, PresumedPosition position) {
        target = strikes.target();
        schedules = new SeriesSchedules(strikes, catalog);
        var groups = BigInteger.valueOf(catalog.stacks().stream().mapToLong(OffensiveGroups::total).sum());
        long points = position.roster().stacks().values().stream().flatMap(java.util.Collection::stream)
                .filter(fighter -> fighter.model().owner() == position.actor())
                .mapToLong(fighter -> fighter.model().remainingMovement() / MovementAllowance.ACTION_COST).sum();
        total = groups.pow(2).add(groups.pow(3));
        longer = groups.signum() > 0 && points > OffensePass.MAX_WAVES;
    }

    boolean required() {
        return target.required();
    }

    boolean advance(SeriesChecks checks) {
        var action = schedules.next();
        if (action.isEmpty()) {
            return false;
        }
        var attempt = checks.evaluate(action.orElseThrow());
        attempts.add(attempt);
        schedules.remember(attempt);
        return true;
    }

    TargetSeries result() {
        return new TargetSeries(target, attempts, total.subtract(BigInteger.valueOf(attempts.size())), longer);
    }
}
