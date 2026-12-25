package com.kniazkov.war.ai.turn;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.RecruitmentView;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Тактика одной стороны на один ход. Каждую попытку учитывает даже при отказе ядра. */
public final class ComputerTurn {
    private final DistanceAtlas atlas;
    private final Set<Cell> managed = new HashSet<>();
    private final Set<UnitId> moved = new HashSet<>();
    private final Set<Long> confirmed = new HashSet<>();
    private Tactics.Action previous;

    /**
     * Начинает ход без ранее рассмотренных заданий.
     * @param atlas расстояния для общей географии этой партии
     */
    public ComputerTurn(DistanceAtlas atlas) {
        this.atlas = atlas;
    }

    /**
     * Выбирает ровно одно действие по сведениям этого игрока.
     * @param position последняя подтверждённая позиция
     * @return ответ, приказ или завершение хода
     */
    public Command next(PlayerPosition position) {
        if (position.canIssueOrders()) {
            var view = position.inspection();
            survivors(view);
            return confirm(view).or(() -> production(view)).or(() -> travel(view))
                    .or(() -> move(position)).orElse(EndTurn.INSTANCE);
        }
        return switch (position.pendingDecision().orElseThrow()) {
            case CastleProductionView ignored -> CastleCommand.Close.INSTANCE;
            case PickupView pickup -> pickup.knights().size() == 1
                    ? BonusCommand.Answer.TAKE_ALL : BonusCommand.Answer.CLOSE;
            case RecruitmentView.Offer ignored -> RecruitmentCommand.ACCEPT;
            default -> throw new IllegalStateException("Нет команды для этого этапа");
        };
    }

    private Optional<Command> confirm(Inspection view) {
        for (var entry : view.ownOrders()) {
            var order = entry.order();
            if (order.goal().awaiting() && confirmed.add(order.sequence())) {
                moved.addAll(order.members());
                if (view.castle(order.destination()).isPresent() || order.goal().pursued().isPresent()) {
                    return Optional.of(issue(new Tactics(atlas, moved).confirm(view, entry)));
                }
                return Optional.of(FieldCommand.Go.INSTANCE);
            }
        }
        return Optional.empty();
    }

    private Optional<Command> production(Inspection view) {
        for (var cell : view.ownCastleCells()) {
            if (managed.add(cell)) {
                var town = view.ownCastle(cell).orElseThrow();
                if (!town.productionBlocked() && town.order().isEmpty()) {
                    var best = product(view, cell, town.products());
                    if (best.isPresent()) {
                        return Optional.of(new CastleCommand.Production(cell, best, false));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private Optional<UnitType> product(Inspection view, Cell cell, List<UnitType> products) {
        boolean isolated = target(view, cell, MovementProfile.LAND).isEmpty();
        return products.stream().filter(UnitType::canJoinGarrison)
                .filter(type -> !isolated || type.canFly()).max(Comparator.comparingInt(UnitType::strength));
    }

    private Optional<Command> travel(Inspection view) {
        for (var entry : view.ownOrders()) {
            var order = entry.order();
            var cell = order.destination();
            if (Collections.disjoint(order.members(), moved) && order.goal().pursued().isEmpty()
                    && view.castle(cell).isEmpty() && view.ownCastle(cell).isEmpty() && view.stack(cell).isEmpty()) {
                moved.addAll(order.members());
                return Optional.of(new FieldCommand.Continue(order.members().stream().min(UnitId::compareTo)
                        .orElseThrow()));
            }
        }
        return Optional.empty();
    }

    private Optional<Command> move(PlayerPosition position) {
        var request = new PassRequest<>(position.key(), position.inspection());
        return request.run(new Tactics(atlas, moved)).valueFor(position.key()).orElseThrow().map(this::issue);
    }

    private Command issue(Tactics.Action action) {
        previous = action;
        moved.addAll(action.members());
        return action.command();
    }

    private void survivors(Inspection view) {
        if (previous != null) {
            // Продолжить можно только с фактически занятой цели, включая захват без боя.
            previous.attack().flatMap(view::ownStack).ifPresent(stack -> {
                for (var unit : stack.units()) {
                    if (previous.members().contains(unit.id()) && unit.remainingMovement() >= 2) {
                        moved.remove(unit.id());
                    }
                }
            });
            previous = null;
        }
    }

    private Optional<Cell> target(Inspection view, Cell from, MovementProfile profile) {
        var castles = view.map().objects(MapObject.Type.CASTLE).stream()
                .filter(object -> view.ownCastle(object.origin()).isEmpty()).toList();
        return atlas.nearest(castles, profile).targetFrom(from).map(MapObject::origin);
    }
}
