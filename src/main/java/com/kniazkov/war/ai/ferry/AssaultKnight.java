package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** P07 использует P05/P06, когда требуется доставить одного рыцаря, а не всю его свиту. */
record AssaultKnight(AssaultQuery query, FleetBoard board, Cell origin, Cell target) {
    /**
     * У одиночного рыцаря без носителей P05/P06 остаётся лишь маршрут самого рыцаря.
     * Каждый его обычный шаг, ожидание и последний удар уже входят в общий прямой P07.
     * Даже занятый или исключённый носитель считается возможным препятствием доказательству:
     * он мог бы оставить опору для посадки или сменить способ движения на другом участке.
     */
    static boolean onlySelf(FleetBoard board, Set<UnitId> members) {
        if (members.size() != 1 || !board.unit(members.iterator().next()).type().canCarryBonuses()) {
            return false;
        }
        return board.cells().stream().flatMap(cell -> board.units(cell).stream())
                .noneMatch(unit -> unit.type().canFly() || !unit.type().canJoinGarrison());
    }

    Optional<AssaultPlan> best() {
        if (query.members().size() != 1) {
            return Optional.empty();
        }
        var knight = query.members().iterator().next();
        if (!board.unit(knight).type().canCarryBonuses()) {
            return Optional.empty();
        }
        var plans = new ArrayList<AssaultPlan>();
        for (var carrier : board.units(origin)) {
            if (carrier.id().equals(knight) || (carrier.type().canFly() || !carrier.type().canJoinGarrison())
                    && available(carrier.id(), knight)) {
                add(knight, carrier.id(), plans);
            }
        }
        return plans.stream().min(AssaultPlan.ORDER);
    }

    private boolean available(UnitId id, UnitId knight) {
        return !query.excluded().contains(id) && query.view().ownUnit(id).orElseThrow().order()
                .map(order -> order.members().contains(knight)).orElse(true);
    }

    private void add(UnitId knight, UnitId carrier, List<AssaultPlan> plans) {
        var journey = new KnightJourney(query.view(), knight, carrier, target, 0, query.excluded());
        var routes = AirSeaPass.INSTANCE.analyze(journey, board);
        Stream.of(routes.direct(), routes.relay(), routes.prepared()).flatMap(Optional::stream)
                .map(this::convert).flatMap(Optional::stream).forEach(plans::add);
    }

    private Optional<AssaultPlan> convert(KnightSchedule schedule) {
        if (schedule.steps().isEmpty()) {
            return Optional.empty();
        }
        var last = schedule.steps().getLast();
        if (last.action() != Action.ATTACK || !last.members().containsAll(query.members())) {
            return Optional.empty();
        }
        var voyage = new AssaultVoyage(board, query.excluded());
        voyage.carriers.addAll(schedule.carriers());
        voyage.carriers.removeAll(query.members());
        for (var step : schedule.steps().subList(0, schedule.steps().size() - 1)) {
            voyage.apply(new AssaultStep(step.round(), step.from(), step.to(), step.members(),
                    step.action(), step.remaining()));
        }
        // Последний приказ P05/P06 может включать длинный перелёт и последующую атаку.
        // P07 заново уточняет этот участок, чтобы начало последней команды было уже у стены.
        return voyage.travel(last.members(), last.from(), target, true)
                ? voyage.finish(query.members()) : Optional.empty();
    }
}
