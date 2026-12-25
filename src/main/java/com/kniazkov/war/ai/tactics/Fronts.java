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
    private final FinalRoutes exact;
    private final List<Bid> bids = new ArrayList<>();
    private final Map<Cell, Integer> counts = new HashMap<>();

    Fronts(Position position, Defense defense) {
        this.position = position;
        this.defense = defense;
        exact = new FinalRoutes(position);
    }

    Optional<Tactics.Action> choose(List<Proposal> plans) {
        var ranked = plans.stream().filter(Proposal::profitable).sorted(Proposal.ORDER).toList();
        if (ranked.isEmpty()) {
            return Optional.empty();
        }
        var inertia = new Inertia(position, ranked);
        var candidates = ranked.stream().filter(plan -> !inertia.repeats(plan)).toList();
        var first = candidates.stream().map(exact::refine).flatMap(Optional::stream).findFirst();
        return first.flatMap(best -> choose(best, candidates, inertia));
    }

    private Optional<Tactics.Action> choose(Proposal best, List<Proposal> candidates, Inertia inertia) {
        if (!nearby(best) || candidates.stream().noneMatch(plan -> different(best, plan))) {
            var retained = exact.refine(inertia.choose(best)).orElse(best);
            return Optional.of(Tactics.action(position, retained));
        }
        for (var plan : candidates) {
            if (nearby(plan) && accepts(plan.target())) {
                exact.refine(plan).filter(this::nearby).ifPresent(refined ->
                        bids.add(bid(refined, position.target(refined.target()),
                                inertia.alternative(plan).flatMap(exact::refine))));
            }
        }
        return next().or(() -> Optional.of(Tactics.action(position, best)));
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
        exact.refine(plan).ifPresent(refined -> bids.add(bid(refined, goal, Optional.empty())));
    }

    private Bid bid(Proposal plan, Objective goal, Optional<Proposal> previous) {
        var ids = plan.forces().stream().flatMap(group -> group.ids().stream()).collect(Collectors.toSet());
        var reply = Counterplay.NONE;
        if (goal != null && nearby(plan) && plan.distance() > plan.group().points()) {
            reply = forecast(goal, plan.forces(), plan.score());
        }
        return new Bid(Tactics.action(position, plan), ids, defense.interests(plan.target()), plan.score(),
                reply, previous);
    }

    void gather(Objective goal, Company force, double score, Tactics.Action order) {
        if (exact.accepts(order)) {
            var reply = forecast(goal, List.of(force), score);
            bids.add(new Bid(order, force.ids(), defense.interests(goal.cell()), score, reply, Optional.empty()));
        }
    }

    private Counterplay forecast(Objective goal, List<Company> forces, double score) {
        return Counterplay.forecast(goal, position.walls(goal.cell()), forces, score, defense.reserves(goal.cell()));
    }

    Optional<Tactics.Action> next() {
        Choice best = null;
        for (int i = 0; i < bids.size(); i++) {
            var first = bids.get(i);
            best = first.alone().prefer(best);
            for (int j = i + 1; j < bids.size(); j++) {
                var second = bids.get(j);
                if (first.compatible(second)) {
                    best = first.pair(second).prefer(best);
                }
            }
        }
        return Optional.ofNullable(best).map(this::retain).map(choice -> choice.lead().order());
    }

    private Choice retain(Choice winner) {
        // По одному изменению относительно исходного результата. Допуски двух фронтов не суммируем.
        var first = replace(winner, winner.lead(), winner.partner());
        var second = winner.partner().flatMap(other -> replace(winner, other, Optional.of(winner.lead())));
        return first.map(choice -> choice.prefer(second.orElse(null))).or(() -> second).orElse(winner);
    }

    private Optional<Choice> replace(Choice winner, Bid changed, Optional<Bid> partner) {
        return changed.previous().map(plan -> bid(plan, position.target(plan.target()), Optional.empty()))
                .filter(next -> partner.isEmpty() || next.compatible(partner.orElseThrow()))
                .map(next -> partner.map(next::pair).orElseGet(next::alone))
                .filter(next -> Inertia.within(winner.secure(), next.secure(),
                        partner.map(Bid::secure).orElse(0.0)));
    }

    private record Bid(Tactics.Action order, Set<UnitId> participants, Set<Cell> interests, double score,
                       Counterplay reply, Optional<Proposal> previous) {
        boolean compatible(Bid other) {
            return Collections.disjoint(interests, other.interests)
                    && Collections.disjoint(participants, other.participants);
        }

        double secure() {
            return score - reply.loss();
        }

        Choice alone() {
            return new Choice(this, Optional.empty(), secure(), score);
        }

        Choice pair(Bid other) {
            double total = score + other.score();
            var lead = secure() >= other.secure() ? this : other;
            return new Choice(lead, Optional.of(lead == this ? other : this),
                    total - reply.together(other.reply()), total);
        }
    }

    /** При одинаковом результате против подвижной обороны сравниваем исходные гарнизоны. */
    private record Choice(Bid lead, Optional<Bid> partner, double secure, double total) {
        Choice prefer(Choice previous) {
            if (previous == null || secure > previous.secure() || secure == previous.secure()
                    && total > previous.total()) {
                return this;
            }
            return previous;
        }
    }
}
