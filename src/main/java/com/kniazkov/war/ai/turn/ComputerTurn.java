package com.kniazkov.war.ai.turn;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.RecruitmentView;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Простая стратегия одной стороны на один ход. Каждую попытку учитывает даже при отказе ядра. */
public final class ComputerTurn {
    private final DistanceAtlas atlas;
    private final Set<Cell> managed = new HashSet<>();
    private final Set<UnitId> moved = new HashSet<>();
    private final Set<Long> confirmed = new HashSet<>();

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
            return confirm(view).or(() -> production(view)).or(() -> move(view)).orElse(EndTurn.INSTANCE);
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
                return Optional.of(FieldCommand.Go.INSTANCE);
            }
        }
        return Optional.empty();
    }

    private Optional<Command> production(Inspection view) {
        for (var cell : view.ownCastleCells()) {
            if (managed.add(cell)) {
                var town = view.ownCastle(cell).orElseThrow();
                if (town.order().isEmpty()) {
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

    private Optional<Command> move(Inspection view) {
        for (var entry : view.ownOrders()) {
            var order = entry.order();
            if (moved.addAll(order.members())) {
                return Optional.of(new FieldCommand.Continue(order.members().iterator().next()));
            }
        }
        for (var cell : view.ownStackCells()) {
            var group = view.ownStack(cell).orElseThrow().units().stream()
                    .filter(unit -> unit.type().canJoinGarrison() && unit.remainingMovement() > 0)
                    .filter(unit -> !moved.contains(unit.id())).limit(8).toList();
            if (!group.isEmpty() && (view.ownCastle(cell).isEmpty() || group.size() >= 2)) {
                group.forEach(unit -> moved.add(unit.id()));
                var order = march(view, cell, group);
                if (order.isPresent()) {
                    return order;
                }
            }
        }
        return Optional.empty();
    }

    private Optional<Command> march(Inspection view, Cell from, List<Unit> group) {
        var profile = new TravelParty(UnitCatalog.V1, group).profile();
        var target = target(view, from, profile);
        if (target.isPresent()) {
            return Optional.of(order(group, target.orElseThrow()));
        }
        var flyers = group.stream().filter(unit -> unit.type().canFly()).toList();
        if (flyers.isEmpty() || profile == MovementProfile.FLIGHT) {
            return Optional.empty();
        }
        return target(view, from, MovementProfile.FLIGHT).map(cell -> order(flyers, cell));
    }

    private Command order(List<Unit> group, Cell target) {
        var members = group.stream().map(Unit::id).collect(Collectors.toSet());
        return new FieldCommand.MoveTo(members, target);
    }

    private Optional<Cell> target(Inspection view, Cell from, MovementProfile profile) {
        var castles = view.map().objects(MapObject.Type.CASTLE).stream()
                .filter(object -> view.ownCastle(object.origin()).isEmpty()).toList();
        return atlas.nearest(castles, profile).targetFrom(from).map(MapObject::origin);
    }
}
