package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.movement.RouteForecast.LastStep;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import com.kniazkov.war.rules.movement.RouteForecast.Visit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Уточняет выбранный общим поиском путь по фактическим остаткам каждого участника. */
public final class RouteSchedule {
    private final RouteGroup group;
    private final RouteBoard board;
    private final TravelParty party;
    private final List<Visit> stops = new ArrayList<>();
    private final List<Visit> pauses = new ArrayList<>();
    private Cell current;
    private int round;
    private List<Integer> points;

    /**
     * Готовит независимый расчёт выбранных участников.
     * @param group точный состав отряда
     */
    public RouteSchedule(RouteGroup group) {
        this.group = group;
        board = group.board();
        party = new TravelParty(board.catalog(), group.units());
    }

    /**
     * Выбирает и уточняет маршрут по тем же правилам, что и исполнитель.
     * @param target место назначения
     * @param previous остаток старого пути
     * @return точный прогноз или явно отмеченная недостижимость
     */
    public RouteForecast forecast(Cell target, List<Cell> previous) {
        current = group.origin();
        round = 0;
        points = party.initial();
        stops.clear();
        pauses.clear();
        var planner = new RoutePlan(group);
        var kind = planner.kind(target);
        if (kind.isEmpty()) {
            return RouteForecast.unreachable();
        }
        boolean shore = board.adjacent(current, target) && board.hostile(target, group.side())
                && !board.map().waterway(target);
        if (!group.mayLeave(shore)) {
            return RouteForecast.unreachable();
        }
        var path = planner.path(target, kind.orElseThrow(), previous);
        if (path.isEmpty()) {
            return RouteForecast.unreachable();
        }
        var action = action(target, kind.orElseThrow());
        if (action == Action.EXPLORE && !group.knight()) {
            return RouteForecast.unreachable();
        }
        return walk(path, action);
    }

    private Action action(Cell target, Kind kind) {
        return switch (kind) {
            case BOARD, APPROACH -> Action.BOARD;
            case LAND -> Action.LAND;
            case TRAVEL -> board.guarded(target) ? Action.EXPLORE
                    : board.hostile(target, group.side()) ? Action.ATTACK : Action.ENTER;
        };
    }

    private RouteForecast walk(List<Cell> path, Action action) {
        int limit = action == Action.ENTER ? path.size() : path.size() - 1;
        for (int i = 0; i < limit; i++) {
            var next = path.get(i);
            if (!board.fits(next, group.units().size())) {
                return blocked(path);
            }
            var step = party.step(board.map(), next, points, board.units(current));
            if (step.isEmpty() || !board.supports(next, group.units())) {
                return RouteForecast.unreachable();
            }
            if (step.orElseThrow().nextRound()) {
                waitRound();
            }
            points = step.orElseThrow().remaining();
            current = next;
            if (board.pickup(current, group.side(), group.units())) {
                // Остаток пути предполагает неизменный набор бонусов. После решения нужен новый расчёт.
                pauses.add(visit());
            }
        }
        var target = path.getLast();
        return action == Action.ENTER ? completed(path, action, target, points) : finish(path, action, target);
    }

    private RouteForecast finish(List<Cell> path, Action action, Cell target) {
        if ((action == Action.BOARD || action == Action.LAND) && !board.fits(target, group.units().size())) {
            return blocked(path);
        }
        if (points.stream().anyMatch(value -> value < MovementAllowance.ACTION_COST)) {
            waitRound();
            points = party.refill(board.units(current));
        }
        var paid = points.stream().map(value -> value - MovementAllowance.ACTION_COST).toList();
        return completed(path, action, target, paid);
    }

    private void waitRound() {
        stops.add(visit());
        round++;
    }

    private Visit visit() {
        return new Visit(current, round, balances(points));
    }

    private RouteForecast blocked(List<Cell> path) {
        return new RouteForecast(Status.BLOCKED, path, stops, pauses, Optional.of(visit()), Optional.empty());
    }

    private RouteForecast completed(List<Cell> path, Action action, Cell target, List<Integer> after) {
        var finalStep = new LastStep(target, action, balances(after));
        return new RouteForecast(Status.REACHED, path, stops, pauses, Optional.of(visit()), Optional.of(finalStep));
    }

    private Map<UnitId, Integer> balances(List<Integer> values) {
        Map<UnitId, Integer> result = new HashMap<>();
        for (int i = 0; i < values.size(); i++) {
            result.put(group.units().get(i).id(), values.get(i));
        }
        return result;
    }
}
