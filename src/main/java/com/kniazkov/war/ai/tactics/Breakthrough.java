package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.TacticalRoutes.Arrival;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Второй выбор при затянувшемся противостоянии, когда обычные операции не оправдывают затрат. */
final class Breakthrough {
    private static final int MAX_ADVANTAGE = 4;
    private final Position position;
    private final Campaign campaign;
    private final Defense defense;
    private final Set<Cell> reserved;
    private final Map<Cell, List<Approach>> fronts = new LinkedHashMap<>();
    private final List<Company> reserves = new ArrayList<>();

    Breakthrough(Position position, Campaign campaign, Defense defense, Set<Cell> reserved) {
        this.position = position;
        this.campaign = campaign;
        this.defense = defense;
        this.reserved = reserved;
        if (campaign.round() > 0) {
            for (var town : position.castles()) {
                if (town.owner() instanceof Side) {
                    fronts.put(town.cell(), new ArrayList<>());
                }
            }
        }
    }

    void consider(Company group, List<Arrival> routes) {
        if (fronts.isEmpty()) {
            return;
        }
        reserves.add(group);
        for (var route : routes) {
            var entries = fronts.get(route.cell());
            if (entries != null) {
                entries.add(new Approach(group, route.points()));
            }
        }
    }

    /** На подтверждении проверяются те же условия, что и при выдаче приказа. */
    static Objective reassess(Position position, Campaign campaign, Cell cell) {
        var target = position.target(cell);
        if (target == null || !(target.owner() instanceof Side) || !campaign.overdue(cell)) {
            return target;
        }
        var castles = position.castles().stream().filter(city -> city.owner() instanceof Side).toList();
        if (!castles.contains(target)) {
            return target;
        }
        return value(position, target, castles.size());
    }

    private static Objective value(Position position, Objective target, int enemies) {
        if (enemies == 1) {
            return target.decisive(position.victory());
        }
        double ratio = (double) position.view.ownCastleCells().size() / enemies;
        // При превосходстве в замках потери восполнимы. Вероятность боя при этом не меняется.
        double gain = target.gain() * Math.clamp(ratio, 1, MAX_ADVANTAGE);
        return new Objective(target.cell(), target.owner(), target.units(), target.defense(), gain, 0);
    }

    Optional<Tactics.Action> next() {
        var order = Comparator.comparingInt(campaign::age).reversed().thenComparing(Cell.ROW_ORDER);
        var sites = fronts.keySet().stream().filter(campaign::overdue).sorted(order).toList();
        var plans = new Fronts(position, defense);
        for (var site : sites) {
            advance(plans, site, true);
        }
        if (fronts.size() == 1 && position.view.ownCastleCells().size() > 1) {
            var site = fronts.keySet().iterator().next();
            if (!campaign.overdue(site)) {
                advance(plans, site, false);
            }
        }
        return plans.next();
    }

    private void advance(Fronts plans, Cell site, boolean attack) {
        if (reserved.contains(site)) {
            return;
        }
        var target = value(position, position.target(site), fronts.size());
        var assault = new Assault(target, defense, reserved);
        var choices = new ArrayList<Proposal>();
        var rally = new Rally(position, target, reserves);
        for (var approach : fronts.get(site)) {
            var group = approach.group();
            var proposal = assault.consider(group, approach.distance());
            if (attack || group.points() < approach.distance()) {
                choices.add(proposal);
            }
            if (approach.distance() <= group.points() + 2 * group.pace()) {
                rally.reinforce(group, proposal.chance());
            }
        }
        if (attack) {
            assault.series(Optional.empty()).ifPresent(choices::add);
        }
        var best = choices.stream().filter(Proposal::profitable).min(Proposal.ORDER);
        rally.offer(plans, best.map(Proposal::score).orElse(0.0));
        best.ifPresent(plan -> plans.offer(plan, target));
    }

    private record Approach(Company group, int distance) {
    }
}
