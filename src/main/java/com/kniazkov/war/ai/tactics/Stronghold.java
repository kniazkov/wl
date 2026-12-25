package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.production.Fortification;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.rules.combat.BattleEstimate;
import java.util.ArrayList;
import java.util.List;

/** Защита одного замка. Сравнение с исходным составом и стенами до каких-либо покупок. */
final class Stronghold {
    private final Campaign campaign;
    private final OwnCastleView town;
    private final Side side;
    private final List<AttackWindow> attacks;
    private final List<Unit> guards;
    private final double initial;
    private final List<Construction.Offer> offers;

    Stronghold(Position position, Campaign campaign, OwnCastleView town, List<Threats.Strike> strikes) {
        this.campaign = campaign;
        this.town = town;
        side = position.view.observer();
        attacks = AttackWindow.possible(side, strikes);
        guards = position.troops(town.castle());
        var current = new Garrison(side, town, guards);
        initial = risk(current, 0, 0);
        offers = options(current);
    }

    List<Construction.Offer> offers() {
        return offers;
    }

    double relief(Company aid) {
        var together = new ArrayList<>(guards);
        together.addAll(aid.units());
        var reinforced = new Garrison(side, town, together);
        double alone = initial - risk(reinforced, 0, 0);
        return Math.max(alone, best(options(reinforced))) - best(offers);
    }

    private double best(List<Construction.Offer> choices) {
        return choices.stream().mapToDouble(Construction.Offer::gain).max().orElse(0);
    }

    private List<Construction.Offer> options(Garrison force) {
        var choices = new ArrayList<Construction.Offer>();
        var walls = town.walls();
        if (walls.level() == Fortification.LIMIT || initial == 0) {
            return List.of();
        }
        boolean later = attacks.stream().anyMatch(attack -> attack.turns() == 2);
        if (later) {
            price(choices, force, 0, 1);
        }
        if (walls.upgradeCost(campaign.round()).isPresent()) {
            price(choices, force, 1, 1);
            if (later && walls.level() + 2 <= Fortification.LIMIT) {
                price(choices, force, 1, 2);
            }
        }
        return List.copyOf(choices);
    }

    private void price(List<Construction.Offer> choices, Garrison force, int now, int total) {
        var walls = town.walls();
        int due = walls.costTo(walls.level() + now);
        int cost = walls.costTo(walls.level() + total);
        if (campaign.permits(due, cost)) {
            double saved = initial - risk(force, now, total);
            double gain = saved + 0.5 * total - cost / 100.0;
            if (saved > 0 && gain > 0) {
                choices.add(new Construction.Offer(due, cost, gain));
            }
        }
    }

    private double risk(Garrison force, int now, int total) {
        double worst = 0;
        for (var attack : attacks) {
            int walls = town.fortification() + (attack.turns() == 1 ? now : total);
            var line = force.at(attack.releases(), walls);
            var battle = BattleEstimate.calculate(attack.waves(), line);
            double loss = battle.victory().doubleValue() * Objective.transfer(town, walls);
            worst = Math.max(worst, loss + battle.damage().doubleValue() - battle.loss().doubleValue());
        }
        return worst;
    }
}
