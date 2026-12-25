package com.kniazkov.war.engine.movement;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.command.OrderGoal;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.List;
import java.util.Optional;

/** Определяет назначение цели и сохраняет личность преследуемого воина. */
public final class Itinerary {
    private final Detachment group;
    private final Board board;

    /**
     * Готовит проверку маршрута одной группы.
     * @param group выделенные воины
     */
    public Itinerary(Detachment group) {
        this.group = group;
        board = group.board();
    }

    /** {@return доступно ли действие всей группе без ожидания нового раунда} */
    public boolean canAct() {
        for (var cell : board.neighbors(group.origin())) {
            var target = board.site(cell);
            var goal = goal(target);
            if (goal.isPresent() && affordable(target, goal.orElseThrow().kind())) {
                return true;
            }
        }
        return false;
    }

    private boolean affordable(Cell target, Kind kind) {
        var world = board.world();
        if (board.hostile(target, group.side())) {
            return group.ready() && group.mayLeave(!world.map().waterway(target));
        }
        if (!group.mayLeave(false) || !board.fits(target, group.ids().size())) {
            return false;
        }
        if (board.guarded(target) || kind != Kind.TRAVEL) {
            return group.ready();
        }
        var party = new TravelParty(world.rules().units(), group.units());
        return party.step(world.map(), target, party.initial()).filter(step -> !step.nextRound()).isPresent();
    }

    /**
     * Определяет смысл щелчка по указанной клетке.
     * @param target место назначения
     * @return назначение нового приказа или пустой результат при недопустимой цели
     */
    public Optional<OrderGoal> goal(Cell target) {
        var from = group.origin();
        boolean near = board.adjacent(from, target);
        if (from.equals(target)) {
            return Optional.empty();
        }
        if (board.hostile(target, group.side())) {
            return hostile(target, near);
        }
        return friendly(target, near);
    }

    private Optional<OrderGoal> friendly(Cell target, boolean near) {
        if (boarding(target)) {
            if (near && !board.fits(target, group.ids().size())) {
                return Optional.empty();
            }
            return Optional.of(new OrderGoal(near ? Kind.BOARD : Kind.APPROACH, Optional.empty(), false));
        }
        if (landing(target, near)) {
            return Optional.of(new OrderGoal(Kind.LAND, Optional.empty(), false));
        }
        if (!group.mobile() || !accessible(target, near)) {
            return Optional.empty();
        }
        return Optional.of(OrderGoal.TRAVEL);
    }

    private boolean boarding(Cell target) {
        return !group.sailing() && board.ship(target, group.side()) && board.world().map().hasGround(group.origin());
    }

    private boolean accessible(Cell target, boolean near) {
        if (board.guarded(target)) {
            return !group.sailing() && (!near || group.knight());
        }
        var world = board.world();
        var party = new TravelParty(world.rules().units(), group.units());
        return board.supports(target, group.units()) && party.step(world.map(), target, party.initial()).isPresent();
    }

    private boolean landing(Cell target, boolean near) {
        return near && !group.sailing() && board.ship(group.origin(), group.side())
                && board.world().map().hasGround(target) && !board.guarded(target);
    }

    private Optional<OrderGoal> hostile(Cell target, boolean near) {
        if (!group.canAttack(target) || !near && !group.mobile()) {
            return Optional.empty();
        }
        var pursued = board.world().troops().fieldStackAt(target).map(stack -> stack.members().getFirst());
        return Optional.of(new OrderGoal(Kind.TRAVEL, pursued, false));
    }

    /**
     * Находит преследуемого или проверяет наличие корабля.
     * @param order прежнее задание
     * @return актуальное место цели, если она ещё существует
     */
    public Optional<Cell> destination(MoveOrder order) {
        var goal = order.goal();
        var target = board.site(order.destination());
        return switch (goal.kind()) {
            case TRAVEL -> goal.pursued().isEmpty() ? Optional.of(target)
                    : board.world().troops().location(goal.pursued().orElseThrow());
            case BOARD, APPROACH -> Optional.of(target).filter(cell -> board.ship(cell, group.side()));
            case LAND -> Optional.of(target).filter(cell -> board.ship(group.origin(), group.side()));
        };
    }

    /**
     * Строит путь до места назначения с текущей клетки.
     * @param target место назначения
     * @param goal назначение последнего шага
     * @param previous оставшаяся часть прежнего пути
     * @return путь, включая клетку отдельного действия
     */
    public List<Cell> path(Cell target, OrderGoal goal, List<Cell> previous) {
        if (board.adjacent(group.origin(), target)) {
            return List.of(target);
        }
        return new RouteSearch(group, target, goal.kind(), previous).find();
    }
}
