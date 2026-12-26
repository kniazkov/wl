package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.ferry.ArrivalPass;
import com.kniazkov.war.ai.ferry.ArrivalPlan;
import com.kniazkov.war.ai.ferry.ArrivalQuery;
import com.kniazkov.war.ai.ferry.ArrivalReplay;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Сопоставляет конкретные маршруты P03–P07 с местом и сроком удара. */
final class DefenseRoutes {
    private final DefenseForces forces;
    private final DefenseClock clock;
    private final Map<RouteKey, List<ArrivalPlan>> cache = new HashMap<>();

    DefenseRoutes(DefenseForces forces, DefenseClock clock) {
        this.forces = forces;
        this.clock = clock;
    }

    List<Candidate> candidates(Reserve reserve, AttackDeadline deadline) {
        var members = forces.members(reserve);
        if (reserve.origin().equals(deadline.castle())) {
            return List.of();
        }
        if (members.size() + forces.units(deadline.castle()).size() > UnitStack.CASTLE_LIMIT) {
            return List.of(rejected(reserve, deadline, Reinforcement.Status.NO_SPACE));
        }
        var query = new ArrivalQuery(forces.view, reserve.origin(), members, deadline.castle(), clock.moment(),
                Set.of());
        var paths = cache.computeIfAbsent(new RouteKey(reserve, deadline.castle()),
                ignored -> ArrivalPass.INSTANCE.analyze(query));
        if (paths.isEmpty()) {
            return List.of(rejected(reserve, deadline, Reinforcement.Status.UNREACHABLE));
        }
        var result = new ArrayList<Candidate>();
        for (int index = 0; index < paths.size(); index++) {
            result.add(candidate(reserve, deadline, index, paths.get(index)));
        }
        return List.copyOf(result);
    }

    private Candidate candidate(Reserve reserve, AttackDeadline deadline, int index, ArrivalPlan path) {
        var arrival = clock.arrival(path.round());
        var incoming = path.arrived().stream().map(forces::defender)
                .sorted(Comparator.comparing(Defender::fighter, FighterRef.ORDER)).toList();
        var status = arrival.compareTo(deadline.attack()) < 0
                ? Reinforcement.Status.READY : Reinforcement.Status.LATE;
        return new Candidate(new Reinforcement(reserve, deadline, index, Optional.of(arrival), incoming, status),
                Optional.of(path));
    }

    static Candidate rejected(Reserve reserve, AttackDeadline deadline, Reinforcement.Status status) {
        return new Candidate(new Reinforcement(reserve, deadline, -1, Optional.empty(), List.of(), status),
                Optional.empty());
    }

    Optional<Garrison> garrison(AttackDeadline deadline, List<ArrivalPlan> paths) {
        return ArrivalReplay.at(forces.view, clock.moment(), paths, clock.lastRound(deadline.attack()),
                        Set.of(deadline.castle()))
                .map(composition -> new Garrison(deadline, forces.defenders(composition.get(deadline.castle()))));
    }

    Optional<DefenseVariant> variant(List<AttackDeadline> attacks, List<Reinforcement> choices,
                                     List<ArrivalPlan> paths) {
        var garrisons = new ArrayList<Garrison>();
        for (var deadline : attacks) {
            var garrison = garrison(deadline, paths);
            if (garrison.isEmpty()) {
                return Optional.empty();
            }
            garrisons.add(garrison.orElseThrow());
        }
        return Optional.of(new DefenseVariant(choices, garrisons));
    }

    private record RouteKey(Reserve reserve, Cell castle) {
    }

    record Candidate(Reinforcement option, Optional<ArrivalPlan> path) {
    }
}
