package com.kniazkov.war.engine.movement;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RoutePlan;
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
        return new RoutePlan(group.routeGroup()).canAct();
    }

    /**
     * Определяет смысл щелчка по указанной клетке и личность преследуемого воина.
     * @param target место назначения
     * @return назначение нового приказа или пустой результат при недопустимой цели
     */
    public Optional<OrderGoal> goal(Cell target) {
        return new RoutePlan(group.routeGroup()).kind(target).map(kind -> {
            var pursued = board.hostile(target, group.side())
                    ? board.world().troops().fieldStackAt(target).map(stack -> stack.members().getFirst())
                    : Optional.<UnitId>empty();
            return new OrderGoal(kind, pursued, false);
        });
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
        return new RoutePlan(group.routeGroup()).path(target, goal.kind(), previous);
    }
}
