package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import java.util.List;
import java.util.Optional;

/** Общий выбор назначения последней клетки и пути к ней. */
public final class RoutePlan {
    private final RouteGroup group;
    private final RouteBoard board;

    /**
     * Готовит расчёт для конкретного выделения.
     * @param group выбранные воины
     */
    public RoutePlan(RouteGroup group) {
        this.group = group;
        board = group.board();
    }

    /** {@return доступно ли действие всей группе без ожидания нового раунда} */
    public boolean canAct() {
        for (var cell : board.neighbors(group.origin())) {
            var target = board.site(cell);
            var goal = kind(target);
            if (goal.isPresent() && affordable(target, goal.orElseThrow())) {
                return true;
            }
        }
        return false;
    }

    private boolean affordable(Cell target, Kind kind) {
        if (board.hostile(target, group.side())) {
            return group.ready() && group.mayLeave(!board.map().waterway(target));
        }
        if (!group.mayLeave(false) || !board.fits(target, group.units().size())) {
            return false;
        }
        if (board.guarded(target) || kind != Kind.TRAVEL) {
            return group.ready();
        }
        var party = new TravelParty(board.catalog(), group.units());
        return party.step(board.map(), target, party.initial()).filter(step -> !step.nextRound()).isPresent();
    }

    /**
     * Определяет смысл щелчка по указанной клетке.
     * @param target место назначения
     * @return назначение нового приказа или пустой результат при недопустимой цели
     */
    public Optional<Kind> kind(Cell target) {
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

    private Optional<Kind> friendly(Cell target, boolean near) {
        if (boarding(target)) {
            if (near && !board.fits(target, group.units().size())) {
                return Optional.empty();
            }
            return Optional.of(near ? Kind.BOARD : Kind.APPROACH);
        }
        if (landing(target, near)) {
            return Optional.of(Kind.LAND);
        }
        if (!group.mobile() || !accessible(target, near)) {
            return Optional.empty();
        }
        return Optional.of(Kind.TRAVEL);
    }

    private boolean boarding(Cell target) {
        return !group.sailing() && board.ship(target, group.side()) && board.map().hasGround(group.origin());
    }

    private boolean accessible(Cell target, boolean near) {
        if (board.guarded(target)) {
            return !group.sailing() && (!near || group.knight());
        }
        var party = new TravelParty(board.catalog(), group.units());
        return board.supports(target, group.units()) && party.step(board.map(), target, party.initial()).isPresent();
    }

    private boolean landing(Cell target, boolean near) {
        return near && !group.sailing() && board.ship(group.origin(), group.side())
                && board.map().hasGround(target) && !board.guarded(target);
    }

    private Optional<Kind> hostile(Cell target, boolean near) {
        if (!group.canAttack(target) || !near && !group.mobile()) {
            return Optional.empty();
        }
        return Optional.of(Kind.TRAVEL);
    }


    /**
     * Строит тот же путь, по которому исполнитель обработает приказ.
     * @param target место назначения
     * @param kind назначение последней клетки
     * @param previous остаток старого пути
     * @return маршрут или пустой список при отсутствии пути
     */
    public List<Cell> path(Cell target, Kind kind, List<Cell> previous) {
        if (board.adjacent(group.origin(), target)) {
            return List.of(target);
        }
        return new RouteSearch(group, target, kind, previous).find();
    }
}
