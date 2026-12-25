package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.rules.combat.BattleEstimate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Сравнение одиночного удара и серий до трёх атак за этот ход. Выдаётся только первое действие. */
final class Assault {
    private final Objective target;
    private final double relief;
    private final boolean reserved;
    private final List<Approach> ready = new ArrayList<>();

    Assault(Objective target, Defense defense, Set<Cell> reserved) {
        this.target = target;
        relief = defense.interception(target.cell());
        this.reserved = reserved.contains(target.cell());
    }

    Proposal consider(Company group, int distance) {
        var approach = new Approach(group, distance);
        if (distance <= group.points()) {
            ready.add(approach);
        }
        return score(approach, List.of(group));
    }

    Optional<Proposal> series(Optional<Company> first) {
        if (ready.size() < 2 || target.units().isEmpty()) {
            return Optional.empty();
        }
        var choices = ready.stream().sorted(Comparator.comparingInt(Approach::strength).reversed())
                .limit(5).toList();
        var proposals = new ArrayList<Proposal>();
        for (var lead : ready) {
            if (first.isEmpty() || lead.group().equals(first.orElseThrow())) {
                extend(lead, choices, proposals);
            }
        }
        return proposals.stream().min(Proposal.ORDER);
    }

    private void extend(Approach lead, List<Approach> choices, List<Proposal> proposals) {
        for (var second : choices) {
            if (second.overlaps(lead)) {
                continue;
            }
            proposals.add(score(lead, List.of(lead.group(), second.group())));
            for (var third : choices) {
                if (!third.overlaps(lead) && !third.overlaps(second)) {
                    proposals.add(score(lead, List.of(lead.group(), second.group(), third.group())));
                }
            }
        }
    }

    private Proposal score(Approach lead, List<Company> waves) {
        var attack = waves.stream().map(Company::attack).toList();
        var battle = BattleEstimate.calculate(attack, target.defense());
        double chance = battle.victory().doubleValue();
        var group = lead.group();
        boolean now = lead.distance() <= group.points();
        double gain = chance * (target.gain() + (now ? relief : 0)) - battle.loss().doubleValue();
        if (target.owner() != Owner.NEUTRAL) {
            gain += battle.damage().doubleValue();
        }
        // Чем дольше поход, тем реже за то же время можно повторить сравнимый захват.
        double delay = Math.max(0, lead.distance() - group.points()) / (double) group.pace();
        double score = gain / (1 + delay);
        if (!now && reserved) {
            score *= 0.5;
        }
        if (group.follows(target.cell())) {
            score *= 1.1;
        }
        return new Proposal(group, target.cell(), chance == 0 ? 0 : score, chance, lead.distance());
    }

    private record Approach(Company group, int distance) {
        int strength() {
            return group.units().stream().mapToInt(unit -> unit.strength()).sum();
        }

        boolean overlaps(Approach other) {
            return !Collections.disjoint(group.ids(), other.group().ids());
        }
    }
}
