package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.CampaignRoutes.Shortcut;
import com.kniazkov.war.ai.distance.TacticalRoutes.Arrival;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.combat.BattleEstimate;
import java.util.List;
import java.util.Set;

/** Сравнивает обход и прорыв к замку. Приказ выдаётся только до первого боя. */
record Passages(Position position, Defense defense, Set<Cell> reserved) {
    List<Arrival> offer(Company group, List<Proposal> plans) {
        var view = position.view;
        var march = position.routes.march(group.origin(), view.observer(), group.profile(),
                group.units().size(), group.points());
        var exact = new FinalRoutes(position);
        for (var cell : view.enemyStackCells()) {
            if (view.map().hasGround(cell)) {
                for (var path : march.through(cell)) {
                    if (path.detour() > group.points() && position.opposingCastle(path.castle().cell())
                            && !exact.ready(group, path.castle().cell())) {
                        consider(group, position.target(cell), path, plans);
                    }
                }
            }
        }
        return march.goals();
    }

    private void consider(Company group, Objective obstacle, Shortcut path, List<Proposal> plans) {
        var assault = new Assault(obstacle, defense, reserved);
        if (!assault.consider(group, path.battle()).profitable()) {
            return;
        }
        var target = position.target(path.castle().cell());
        var attack = List.of(group.attack());
        // Потерянные на перевале бойцы не участвуют в штурме. Ущерб и потери считаем один раз.
        var battle = BattleEstimate.calculate(attack, obstacle.defense().followedBy(target.defense()));
        if (battle.victory().signum() == 0) {
            return;
        }
        double gain = target.gain(battle, 0, attack);
        boolean taken = reserved.contains(target.cell()) || reserved.contains(obstacle.cell());
        double score = Assault.discounted(group, path.castle().points(), gain, taken);
        plans.add(new Proposal(group, obstacle.cell(), score, battle.victory().doubleValue(), path.battle()));
    }
}
