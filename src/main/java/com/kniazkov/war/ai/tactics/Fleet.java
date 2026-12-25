package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.distance.FerryRoutes;
import com.kniazkov.war.ai.distance.FerryRoutes.Crossing;
import com.kniazkov.war.ai.ferry.FerryPass;
import com.kniazkov.war.ai.ferry.FerryQuery;
import com.kniazkov.war.ai.ferry.FerryStep;
import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Рейсы одной стороны за ход. Следующее действие строится заново после каждого перехода. */
public final class Fleet {
    private final DistanceAtlas atlas;
    private final Set<Command> attempted = new HashSet<>();
    private final Set<FerryStep> ferryAttempts = new HashSet<>();
    private final Set<UnitId> idle = new HashSet<>();
    private final Set<UnitId> assigned = new HashSet<>();
    private final Set<UnitId> landed = new HashSet<>();
    private final Set<UnitId> reserved = new HashSet<>();
    private final Map<Set<UnitId>, Set<UnitId>> commitments = new HashMap<>();

    /**
     * Начинает расчёт с фактического расположения кораблей и пассажиров.
     * @param atlas география партии
     */
    public Fleet(DistanceAtlas atlas) {
        this.atlas = atlas;
    }

    /**
     * {@return один приказ на посадку, рейс или высадку, если он возможен}
     * @param view доступные владельцу сведения
     * @param used уже занятые на суше воины
     */
    public Optional<Command> next(Inspection view, Set<UnitId> used) {
        reserved.clear();
        var ships = ships(view);
        var active = ships.stream().filter(ship -> !ship.passengers().isEmpty()).map(Vessel::cargo).toList();
        commitments.keySet().retainAll(active);
        for (var ship : ships) {
            approach(view, ship).ifPresent(order -> reserved.addAll(order.members()));
        }
        if (ships.stream().allMatch(ship -> idle.contains(ship.ship().id()))) {
            return Optional.empty();
        }
        var position = new Position(atlas, view);
        var excluded = new HashSet<>(used);
        excluded.addAll(landed);
        excluded.addAll(reserved);
        excluded.addAll(new Defense(position).reserve());
        return choose(position, ships, excluded, used);
    }

    private Optional<Command> choose(Position position, List<Vessel> ships, Set<UnitId> excluded,
                                     Set<UnitId> used) {
        for (var ship : ships) {
            if (!idle.contains(ship.ship().id()) && !committed(ship) && available(ship, used)) {
                var command = plan(position, ship, excluded, used);
                if (command.isPresent() && attempted.add(command.orElseThrow())) {
                    assign(ship, command.orElseThrow());
                    return command;
                }
                if (command.isPresent()) {
                    commitments.remove(ship.cargo());
                }
                idle.add(ship.ship().id());
            }
        }
        return Optional.empty();
    }

    private static boolean available(Vessel ship, Set<UnitId> used) {
        return !used.contains(ship.ship().id()) && ship.cargo().stream().noneMatch(used::contains);
    }

    private void assign(Vessel ship, Command command) {
        assigned.add(ship.ship().id());
        assigned.addAll(ship.cargo());
        if (command instanceof FieldCommand.MoveTo move) {
            assigned.addAll(move.units());
        }
    }

    /** {@return занятый рейсами транспорт и участники, которых нельзя отдать P05/P06} */
    public Set<UnitId> transportAssignments() {
        var result = new HashSet<>(assigned);
        commitments.forEach((cargo, ships) -> {
            result.addAll(cargo);
            result.addAll(ships);
        });
        return Set.copyOf(result);
    }

    /** {@return участники перевозок, которым пока нельзя давать отдельные сухопутные приказы} */
    public Set<UnitId> reserved() {
        return Set.copyOf(reserved);
    }

    private List<Vessel> ships(Inspection view) {
        var result = new ArrayList<Vessel>();
        for (var cell : view.ownStackCells()) {
            if (view.map().waterway(cell)) {
                var stack = view.ownStack(cell).orElseThrow().units();
                Vessel.at(cell, stack).ifPresent(ship -> {
                    stack.forEach(unit -> reserved.add(unit.id()));
                    result.add(ship);
                });
            }
        }
        result.sort(Comparator.comparing(ship -> ship.passengers().isEmpty()));
        return result;
    }

    private boolean committed(Vessel ship) {
        return ship.passengers().isEmpty() && commitments.values().stream()
                .anyMatch(ids -> ids.contains(ship.ship().id()));
    }

    private Optional<Command> plan(Position position, Vessel ship, Set<UnitId> excluded, Set<UnitId> used) {
        var routes = atlas.ferry(position.view, ship.cell(), ship.passengers().size());
        var pending = approach(position.view, ship);
        if (pending.isPresent()) {
            var order = pending.orElseThrow();
            int size = position.troops(ship.cell()).size() + order.members().size();
            var id = order.members().iterator().next();
            var from = position.view.ownUnit(id).orElseThrow().cell();
            if (size > UnitStack.FIELD_LIMIT || routes.to(from).isEmpty()) {
                return Optional.of(new CancelOrder(order.members()));
            }
            return waitFor(position.view, order);
        }
        var mission = new Expedition(position, atlas.coasts(), routes);
        if (!ship.passengers().isEmpty()) {
            return mission.destination(ship).or(() -> refuge(position, routes))
                    .flatMap(path -> deliver(position.view, ship, path, used));
        }
        return mission.pickup(excluded).flatMap(pickup -> {
            reserved.addAll(pickup.force().ids());
            excluded.addAll(pickup.force().ids());
            return collect(ship, pickup);
        });
    }

    private Optional<MoveOrder> approach(Inspection view, Vessel ship) {
        return view.ownOrders().stream().map(OrderView::order).filter(this::boarding)
                .filter(order -> order.destination().equals(ship.cell())).findFirst();
    }

    private boolean boarding(MoveOrder order) {
        return order.goal().kind() == Kind.APPROACH || order.goal().kind() == Kind.BOARD;
    }

    private Optional<Command> waitFor(Inspection view, MoveOrder order) {
        var start = new FieldCommand.MoveTo(order.members(), order.destination());
        var member = order.members().stream().min(UnitId::compareTo).orElseThrow();
        if (attempted.contains(start) || view.ownUnit(member).orElseThrow().unit().remainingMovement() < 2) {
            return Optional.empty();
        }
        return Optional.of(new FieldCommand.Continue(member));
    }

    private Optional<Crossing> refuge(Position position, FerryRoutes routes) {
        return position.view.ownCastleCells().stream().map(routes::to).flatMap(Optional::stream)
                .min(Comparator.comparingInt(path -> path.sailing() + path.walking() * 2));
    }

    private Optional<Command> collect(Vessel ship, Expedition.Pickup pickup) {
        var path = pickup.path();
        if (path.sailing() > 0) {
            return sail(ship, path.berth());
        }
        var group = pickup.force();
        if (group.points() < 2) {
            return Optional.empty();
        }
        return Optional.of(new FieldCommand.MoveTo(group.ids(), ship.cell()));
    }

    private Optional<Command> deliver(Inspection view, Vessel ship, Crossing path, Set<UnitId> used) {
        var cargo = ship.cargo();
        var excluded = new HashSet<>(used);
        commitments.forEach((members, vessels) -> {
            if (!members.equals(cargo)) {
                excluded.addAll(vessels);
            }
        });
        int departure = ship.points() == 0 && path.sailing() > 0 ? 1 : 0;
        var query = new FerryQuery(view, ship.ship().id(), cargo, path.berth(), path.bank(), departure, excluded);
        var selected = FerryPass.INSTANCE.analyze(query).best();
        if (selected.isEmpty()) {
            commitments.remove(cargo);
            return Optional.empty();
        }
        var schedule = selected.orElseThrow();
        commitments.put(cargo, schedule.ships());
        return schedule.next().map(step -> {
            var command = step.command();
            // После изменения состава, положения или очков тот же приказ становится новым действием.
            if (ferryAttempts.add(step)) {
                attempted.remove(command);
            }
            if (step.kind() == FerryStep.Kind.LAND || step.kind() == FerryStep.Kind.ATTACK_SHORE) {
                landed.addAll(cargo);
            }
            return command;
        });
    }

    private Optional<Command> sail(Vessel ship, Cell target) {
        return ship.points() == 0 ? Optional.empty() : Optional.of(ship.sail(target));
    }

}
