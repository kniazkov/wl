package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Совместный выбор двух задач. Исполняется первый приказ, затем оценивается новая позиция. */
final class Fronts {
    private static final int GOALS = 12;
    private static final int ALTERNATIVES = 4;
    private final Position position;
    private final Defense defense;
    private final List<Bid> bids = new ArrayList<>();
    private final Map<Cell, Integer> counts = new HashMap<>();

    Fronts(Position position, Defense defense) {
        this.position = position;
        this.defense = defense;
    }

    Optional<Tactics.Action> choose(List<Proposal> plans) {
        var ranked = plans.stream().filter(Proposal::profitable).sorted(Proposal.ORDER).toList();
        if (ranked.isEmpty()) {
            return Optional.empty();
        }
        var best = ranked.getFirst();
        if (!nearby(best) || ranked.stream().noneMatch(plan -> different(best, plan))) {
            return Optional.of(Tactics.action(position, best));
        }
        for (var plan : ranked) {
            if (nearby(plan) && accepts(plan.target())) {
                offer(plan, position.target(plan.target()));
            }
        }
        return next();
    }

    private boolean different(Proposal first, Proposal other) {
        return !other.target().equals(first.target()) && nearby(other);
    }

    /** Переброска за один ход не должна разворачивать колонны в глубоком тылу. */
    private boolean nearby(Proposal plan) {
        var site = plan.target();
        return position.town(site) != null || position.opposingCastle(site)
                && plan.distance() <= plan.group().points() + plan.group().pace();
    }

    private boolean accepts(Cell site) {
        if (counts.size() >= GOALS && !counts.containsKey(site)) {
            return false;
        }
        return counts.merge(site, 1, Integer::sum) <= ALTERNATIVES;
    }

    void offer(Proposal plan, Objective goal) {
        var ids = plan.forces().stream().flatMap(group -> group.ids().stream()).collect(Collectors.toSet());
        var reply = Counterplay.NONE;
        if (goal != null && nearby(plan) && plan.distance() > plan.group().points()) {
            reply = forecast(goal, plan.forces(), plan.score());
        }
        bids.add(new Bid(Tactics.action(position, plan), ids, defense.interests(plan.target()), plan.score(), reply));
    }

    void gather(Objective goal, Company force, double score, Tactics.Action order) {
        var reply = forecast(goal, List.of(force), score);
        bids.add(new Bid(order, force.ids(), defense.interests(goal.cell()), score, reply));
    }

    private Counterplay forecast(Objective goal, List<Company> forces, double score) {
        return Counterplay.forecast(goal, position.walls(goal.cell()), forces, score, defense.reserves(goal.cell()));
    }

    Optional<Tactics.Action> next() {
        Choice best = null;
        for (int i = 0; i < bids.size(); i++) {
            var first = bids.get(i);
            best = new Choice(first, first.secure(), first.score()).prefer(best);
            for (int j = i + 1; j < bids.size(); j++) {
                var second = bids.get(j);
                if (first.compatible(second)) {
                    best = first.pair(second).prefer(best);
                }
            }
        }
        return Optional.ofNullable(best).map(choice -> choice.lead().order());
    }

    private record Bid(Tactics.Action order, Set<UnitId> participants, Set<Cell> interests, double score,
                       Counterplay reply) {
        boolean compatible(Bid other) {
            return Collections.disjoint(interests, other.interests)
                    && Collections.disjoint(participants, other.participants);
        }

        double secure() {
            return score - reply.loss();
        }

        Choice pair(Bid other) {
            double total = score + other.score();
            var lead = secure() >= other.secure() ? this : other;
            return new Choice(lead, total - reply.together(other.reply()), total);
        }
    }

    /** При одинаковом результате против подвижной обороны сравниваем исходные гарнизоны. */
    private record Choice(Bid lead, double secure, double total) {
        Choice prefer(Choice previous) {
            if (previous == null || secure > previous.secure() || secure == previous.secure()
                    && total > previous.total()) {
                return this;
            }
            return previous;
        }
    }
}
