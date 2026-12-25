package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.engine.movement.Board;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.movement.Itinerary;
import com.kniazkov.war.engine.movement.MoveQueue;
import com.kniazkov.war.engine.state.March;
import java.util.ArrayList;
import java.util.List;

/** Один проход очереди. Только прямой приказ или подтверждение у цели разрешает действие. */
final class Movement {
    private final List<MoveEvent> events;
    private final GameState game;
    private final Side side;
    private final MoveOrder order;
    private final Detachment group;
    private final Itinerary plan;
    private final boolean fresh;

    private Movement(GameState game, Side side, MoveOrder order, boolean fresh, List<MoveEvent> events) {
        this.events = events;
        this.fresh = fresh;
        this.game = game;
        this.side = side;
        this.order = order;
        group = Detachment.select(game.world(), side, order.members()).orElseThrow();
        plan = new Itinerary(group);
    }

    static CommandExecution start(GameState game, Side side, MoveOrder order, boolean near) {
        var events = new ArrayList<MoveEvent>();
        var result = new Movement(game, side, order, true, events).execute(near).game();
        var next = result.turn().phase() == TurnPhase.PICKUP
                ? interrupt(result, side, List.of(order.sequence())) : result;
        return CommandExecution.applied(next).withEvents(events);
    }

    static CommandExecution run(GameState game, Side side, List<Long> queue, boolean confirmed) {
        var events = new ArrayList<MoveEvent>();
        var current = game;
        for (int i = 0; i < queue.size(); i++) {
            var order = current.world().snapshot().orders().number(side, queue.get(i));
            if (order.isEmpty()) {
                continue;
            }
            var action = new Movement(current, side, order.orElseThrow(), false, events);
            var result = action.execute(confirmed);
            current = result.game();
            if (current.turn().phase() == TurnPhase.PICKUP) {
                current = interrupt(current, side, queue.subList(i, queue.size()));
                break;
            }
            if (result.stop() || current.turn().phase() != TurnPhase.ORDERS) {
                break;
            }
        }
        return CommandExecution.changed(game, current).withEvents(events);
    }

    private static GameState interrupt(GameState game, Side side, List<Long> queue) {
        var state = game.snapshot();
        var orders = game.world().snapshot().orders();
        var rest = queue.stream().filter(number -> orders.number(side, number).isPresent()).toList();
        if (rest.isEmpty()) {
            return game;
        }
        var pending = new PendingPickups(state.pendingPickups().bySide(), rest);
        return game.transition(game.world(), game.turn(), state.messages(), state.random(),
                state.recruitment(), pending);
    }

    private Result execute(boolean confirmed) {
        var destination = plan.destination(order);
        if (destination.isEmpty()) {
            return cancel();
        }
        var target = destination.orElseThrow();
        var kind = order.goal().kind();
        if (kind == Kind.LAND || kind == Kind.BOARD) {
            return transfer(target, kind == Kind.LAND);
        }
        if (new MoveQueue(game.world(), side).waiting(order)) {
            return new Result(game, false);
        }
        if (group.board().adjacent(group.origin(), target) && special(target)) {
            return approach(target, confirmed);
        }
        if (!group.mobile() || !group.mayLeave(false)) {
            return new Result(game, false);
        }
        return march(target);
    }

    private boolean special(Cell target) {
        return group.board().guarded(target) || group.board().hostile(target, side)
                || order.goal().kind() == Kind.APPROACH;
    }

    private Result march(Cell target) {
        var remaining = order.route().subList(order.cursor(), order.route().size());
        var path = fresh ? remaining : plan.path(target, order.goal(), remaining);
        if (path.isEmpty()) {
            return new Result(game, false);
        }
        var world = new March(game.world()).redirect(order, path, order.goal().waiting(false));
        var journey = new Journey(world, group);
        var step = journey.walk(path, special(target));
        record(journey.steps());
        if (step == game.world()) {
            return new Result(game, false);
        }
        var location = step.troops().location(group.units().getFirst().id()).orElseThrow();
        var next = location.equals(group.origin()) ? game.transition(step, game.turn(), RoundMessages.EMPTY)
                : game.pickups().afterEvent(side, step, List.of(location));
        var active = step.snapshot().orders().number(side, order.sequence());
        if (active.isPresent() && next.turn().phase() == TurnPhase.ORDERS
                && special(target) && group.board().adjacent(location, target)) {
            return new Movement(next, side, active.orElseThrow(), false, events).approach(target, false);
        }
        return new Result(next, false);
    }

    private Result approach(Cell target, boolean confirmed) {
        var board = group.board();
        boolean boarding = order.goal().kind() == Kind.APPROACH;
        if (!canApproach(target)) {
            return cancel();
        }
        if (!group.ready() || !group.mayLeave(board.hostile(target, side) && !game.world().map().waterway(target))) {
            return new Result(game, false);
        }
        if (!confirmed) {
            var world = new March(game.world()).redirect(order, List.of(target), order.goal().waiting(true));
            return new Result(CommandExecution.afterOrders(game, world).state(), true);
        }
        if (boarding) {
            return transfer(target, false);
        }
        return fight(target);
    }

    private Result fight(Cell target) {
        var next = Encounter.resolve(game, group, target);
        var after = new Board(next.world());
        boolean ruins = group.board().guarded(target);
        boolean success = ruins ? !after.guarded(target) : after.units(target).stream()
                .anyMatch(unit -> unit.owner() == side);
        int attackers = (int) group.ids().stream().filter(id -> next.world().unit(id).isEmpty()).count();
        int defenders = (int) group.board().units(target).stream()
                .filter(unit -> next.world().unit(unit.id()).isEmpty()).count();
        events.add(new MoveEvent.Fight(side, target, ruins, success, attackers, defenders));
        return new Result(next, true);
    }

    private void record(List<Cell> steps) {
        if (!steps.isEmpty()) {
            var types = group.units().stream().map(unit -> unit.type()).toList();
            events.add(new MoveEvent.Walk(side, group.origin(), types, steps));
        }
    }

    private boolean canApproach(Cell target) {
        var board = group.board();
        if (board.guarded(target)) {
            return group.knight() && !group.sailing();
        }
        return !board.hostile(target, side) || group.canAttack(target);
    }

    private Result transfer(Cell target, boolean landing) {
        var board = group.board();
        if (!board.adjacent(group.origin(), target) || group.sailing()) {
            return cancel();
        }
        if (board.hostile(target, side) || !board.fits(target, group.ids().size())) {
            return landing ? new Result(game, true) : cancel();
        }
        if (!group.ready() || !group.mayLeave(false)) {
            return new Result(game, landing);
        }
        return completeTransfer(target, landing);
    }

    private Result completeTransfer(Cell target, boolean landing) {
        record(List.of(target));
        var arrival = new March(group.pay()).arrive(side, group.ids(), target);
        var voyage = new MoveQueue(arrival, side).first(target);
        if (!landing && voyage.isPresent()) {
            arrival = new March(arrival).board(voyage.orElseThrow(), group.ids());
        }
        return new Result(game.pickups().afterEvent(side, arrival, List.of(target)), false);
    }

    private Result cancel() {
        var state = game.world().troops().cancel(side, order.members());
        return new Result(CommandExecution.afterOrders(game, state).state(), false);
    }

    private record Result(GameState game, boolean stop) {
    }
}
