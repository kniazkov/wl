package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.distance.FerryRoutes;
import com.kniazkov.war.ai.distance.FerryRoutes.Crossing;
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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Рейсы одной стороны за ход. Следующее действие строится заново после каждого перехода. */
public final class Fleet {
    private final DistanceAtlas atlas;
    private final Set<Command> attempted = new HashSet<>();
    private final Set<UnitId> idle = new HashSet<>();
    private final Set<UnitId> landed = new HashSet<>();
    private final Set<UnitId> reserved = new HashSet<>();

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
        for (var ship : ships) {
            if (!idle.contains(ship.ship().id())) {
                var command = plan(position, ship, ships, excluded);
                if (command.isPresent() && attempted.add(command.orElseThrow())) {
                    return command;
                }
                idle.add(ship.ship().id());
            }
        }
        return Optional.empty();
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

    private Optional<Command> plan(Position position, Vessel ship, List<Vessel> ships, Set<UnitId> excluded) {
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
                    .flatMap(path -> deliver(ship, path, routes, ships));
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

    private Optional<Command> deliver(Vessel ship, Crossing path, FerryRoutes routes, List<Vessel> ships) {
        if (path.sailing() > 0) {
            var stop = relay(ship, path, routes, ships);
            return sail(ship, stop);
        }
        if (ship.passengers().stream().anyMatch(unit -> unit.remainingMovement() < 2)) {
            return Optional.empty();
        }
        var cargo = ship.cargo();
        landed.addAll(cargo);
        return Optional.of(new FieldCommand.MoveTo(cargo, path.bank()));
    }

    private Optional<Command> sail(Vessel ship, Cell target) {
        return ship.points() == 0 ? Optional.empty() : Optional.of(ship.sail(target));
    }

    private Cell relay(Vessel ship, Crossing path, FerryRoutes routes, List<Vessel> ships) {
        var result = path.berth();
        int reach = ship.points();
        if (reach < path.sailing() && ship.passengers().size() < UnitStack.FIELD_LIMIT - 1) {
            for (var other : ships) {
                int distance = routes.meeting(other.cell(), path.berth());
                int combined = distance + other.points();
                if (other.passengers().isEmpty() && distance > 0 && distance <= ship.points() && combined > reach) {
                    result = other.cell();
                    reach = combined;
                }
            }
        }
        return result;
    }
}
