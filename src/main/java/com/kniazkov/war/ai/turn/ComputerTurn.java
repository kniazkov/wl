package com.kniazkov.war.ai.turn;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.knights.KnightExchange;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.tactics.Fleet;
import com.kniazkov.war.ai.tactics.KnightTransfer;
import com.kniazkov.war.ai.tactics.Mobilization;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.RecruitmentView;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/** Тактика одной стороны на один ход. Каждую попытку учитывает даже при отказе ядра. */
public final class ComputerTurn {
    private final DistanceAtlas atlas;
    private final Fleet fleet;
    private final KnightTransfer transfer;
    private final KnightExchange exchange = new KnightExchange();
    private final Set<Command> requests = new HashSet<>();
    private final Set<Cell> managed = new HashSet<>();
    private final ArrayDeque<Command> changes = new ArrayDeque<>();
    private final Set<UnitId> moved = new HashSet<>();
    private final Set<Long> confirmed = new HashSet<>();
    private Tactics.Action previous;

    /**
     * Начинает ход без ранее рассмотренных заданий.
     * @param atlas расстояния для общей географии этой партии
     */
    public ComputerTurn(DistanceAtlas atlas) {
        this.atlas = atlas;
        fleet = new Fleet(atlas);
        transfer = new KnightTransfer(atlas);
    }

    /**
     * Выбирает ровно одно действие по сведениям этого игрока.
     * @param position последняя подтверждённая позиция
     * @return ответ, приказ или завершение хода
     */
    public Command next(PlayerPosition position) {
        var request = new PassRequest<>(position.key(), position);
        var graph = request.run(PositionGraphPass.INSTANCE).valueFor(position.key()).orElseThrow();
        return decide(graph);
    }

    private Command decide(PositionGraph position) {
        if (position.canIssueOrders()) {
            var view = position.facts();
            survivors(view);
            return exchange.next(view).or(() -> confirm(position))
                    .or(() -> production(view)).or(() -> transfer.next(view, transferBusy()))
                    .or(() -> fleet.next(view, transportBusy()))
                    .or(() -> travel(view))
                    .or(() -> move(position)).orElse(EndTurn.INSTANCE);
        }
        return switch (position.pendingDecision().orElseThrow()) {
            case CastleProductionView ignored -> CastleCommand.Close.INSTANCE;
            case PickupView pickup -> exchange.answer(position.facts(), pickup);
            case RecruitmentView.Offer ignored -> RecruitmentCommand.ACCEPT;
            default -> throw new IllegalStateException("Нет команды для этого этапа");
        };
    }

    private Optional<Command> confirm(PositionGraph position) {
        var view = position.facts();
        for (var entry : view.ownOrders()) {
            var order = entry.order();
            if (order.goal().awaiting() && confirmed.add(order.sequence())) {
                if (order.goal().kind() == Kind.APPROACH) {
                    return Optional.of(FieldCommand.Go.INSTANCE);
                }
                moved.addAll(order.members());
                if (view.map().objectAt(order.destination()).isPresent() || order.goal().pursued().isPresent()) {
                    var tactics = new Tactics(atlas, moved, position);
                    return Optional.of(issue(tactics.confirm(view, entry)));
                }
                return Optional.of(FieldCommand.Go.INSTANCE);
            }
        }
        return Optional.empty();
    }

    private Optional<Command> production(Inspection view) {
        if (!managed.containsAll(view.ownCastleCells())) {
            var yards = new Shipyards(atlas.coasts(), view);
            var plan = new Mobilization(atlas, view);
            var ports = yards.ports();
            var release = yards.release().or(() -> plan.recover(moved, ports)).filter(requests::add);
            if (release.isPresent()) {
                return release;
            }
            changes.addAll(plan.plan(managed, yards.ships(), ports));
            managed.addAll(view.ownCastleCells());
        }
        return Optional.ofNullable(changes.poll());
    }

    private Optional<Command> travel(Inspection view) {
        for (var entry : view.ownOrders()) {
            var order = entry.order();
            var cell = order.destination();
            if (Collections.disjoint(order.members(), moved) && Collections.disjoint(order.members(), fleet.reserved())
                    && Collections.disjoint(order.members(), transfer.reserved())
                    && order.goal().pursued().isEmpty()
                    && view.map().objectAt(cell).isEmpty() && view.stack(cell).isEmpty()) {
                moved.addAll(order.members());
                return Optional.of(new FieldCommand.Continue(order.members().stream().min(UnitId::compareTo)
                        .orElseThrow()));
            }
        }
        return Optional.empty();
    }

    private Optional<Command> move(PositionGraph position) {
        var request = new PassRequest<>(position.key(), position.facts());
        var busy = transportBusy();
        busy.addAll(fleet.reserved());
        var tactics = new Tactics(atlas, busy, position);
        return request.run(tactics).valueFor(position.key()).orElseThrow().map(this::issue);
    }

    private Set<UnitId> transferBusy() {
        var busy = new HashSet<>(moved);
        busy.addAll(fleet.transportAssignments());
        return busy;
    }

    private Set<UnitId> transportBusy() {
        var busy = new HashSet<>(moved);
        busy.addAll(transfer.reserved());
        return busy;
    }

    private Command issue(Tactics.Action action) {
        previous = action;
        moved.addAll(action.members());
        return action.command();
    }

    private void survivors(Inspection view) {
        if (previous != null) {
            // Продолжить можно только с фактически занятой цели, включая захват без боя.
            previous.destination().flatMap(view::ownStack).ifPresent(stack -> {
                for (var unit : stack.units()) {
                    if (previous.members().contains(unit.id()) && unit.remainingMovement() >= 2) {
                        moved.remove(unit.id());
                    }
                }
            });
            previous = null;
        }
    }
}
