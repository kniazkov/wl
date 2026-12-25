package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.MarchStage;
import com.kniazkov.war.rules.movement.TravelTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Продолжения начатых походов среди уже проверенных выгодных вариантов. */
final class Inertia {
    private final Map<Set<UnitId>, Proposal> active = new HashMap<>();
    private final Map<Set<UnitId>, Cell> repeats = new HashMap<>();

    Inertia(Position position, List<Proposal> ranked) {
        for (var plan : ranked) {
            var group = plan.group();
            if (group.follows(plan.target()) && plan.forces().size() == 1 && plan.profitable()) {
                var stage = position.campaign.marches().get(group.order().orElseThrow().sequence());
                if (stage != null && timely(position, plan, stage)) {
                    active.putIfAbsent(group.ids(), plan);
                    RepeatedRoute.departure(stage.legs(), group.origin())
                            .ifPresent(site -> repeats.put(group.ids(), site));
                }
            }
        }
    }

    private boolean timely(Position position, Proposal plan, MarchStage stage) {
        var group = plan.group();
        var order = group.order().orElseThrow();
        int remaining = stage.deadline() - position.campaign.round();
        if (remaining < 0 || !stage.target().equals(plan.target()) || order.goal().awaiting()
                || order.goal().pursued().isPresent() || order.cursor() == order.route().size() - 1
                || !clear(position, order)) {
            return false;
        }
        boolean encounter = position.target(plan.target()) != null
                || position.view.guardedRuinsCells().contains(plan.target());
        var delay = TravelTime.delay(position.view.map(), UnitCatalog.V1, group.units(), order, encounter);
        return delay.isPresent() && delay.orElseThrow() <= remaining;
    }

    private boolean clear(Position position, MoveOrder order) {
        for (int i = order.cursor(); i < order.route().size() - 1; i++) {
            var cell = order.route().get(i);
            int limit = position.town(cell) == null ? UnitStack.FIELD_LIMIT : UnitStack.CASTLE_LIMIT;
            if (position.target(cell) != null || position.view.guardedRuinsCells().contains(cell)
                    || position.troops(cell).size() + order.members().size() > limit) {
                return false;
            }
        }
        return true;
    }

    /** Срочную помощь, удар в этом ходу и совместные атаки не откладываем ради марша. */
    Optional<Proposal> alternative(Proposal plan) {
        var previous = active.get(plan.group().ids());
        if (previous == null || plan.forces().size() != 1 || plan.distance() <= plan.group().points()
                || plan.target().equals(previous.target())) {
            return Optional.empty();
        }
        return Optional.of(previous);
    }

    boolean repeats(Proposal plan) {
        return plan.target().equals(repeats.get(plan.group().ids())) && alternative(plan).isPresent();
    }

    Proposal choose(Proposal best) {
        return alternative(best).filter(plan -> within(best.score(), plan.score(), 0)).orElse(best);
    }

    /** Допуск берём только от оставшейся выгоды. Очки независимого фронта вычитаем. */
    static boolean within(double best, double continuation, double stopped) {
        double gain = continuation - stopped;
        return gain > 0 && best <= continuation + 0.05 * gain;
    }
}
