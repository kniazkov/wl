package com.kniazkov.war.engine.movement;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/** Порядок исполнения с приоритетом высадки, затем посадки перед первым рейсом. */
public final class MoveQueue {
    private final WorldState world;
    private final List<MoveOrder> orders;

    /**
     * Сохраняет порядок выдачи до начала прохода.
     * @param world позиция перед командой
     * @param side владелец маршрутов
     */
    public MoveQueue(WorldState world, Side side) {
        this.world = world;
        orders = world.snapshot().orders().queue(side);
    }

    /** {@return порядок номеров без повторного исполнения одного приказа} */
    public List<Long> sequences() {
        var queue = new LinkedHashSet<Long>();
        for (var order : orders) {
            boolean board = order.goal().kind() == Kind.BOARD;
            if (board || voyage(order)) {
                var cell = board ? order.destination() : origin(order);
                transfers(cell, Kind.LAND).forEach(item -> queue.add(item.sequence()));
                if (!board) {
                    transfers(cell, Kind.BOARD).forEach(item -> queue.add(item.sequence()));
                }
            }
            queue.add(order.sequence());
        }
        return List.copyOf(queue);
    }

    /**
     * Ищет рейс для новых пассажиров.
     * @param cell открытая вода
     * @return первый рейс от этой клетки
     */
    public Optional<MoveOrder> first(Cell cell) {
        return orders.stream().filter(this::voyage).filter(order -> origin(order).equals(cell)).findFirst();
    }

    /**
     * Проверяет незавершённые посадки и высадки у корабля.
     * @param order приказ отправиться
     * @return должен ли рейс дождаться пассажиров
     */
    public boolean waiting(MoveOrder order) {
        if (!voyage(order)) {
            return false;
        }
        var cell = origin(order);
        return !transfers(cell, Kind.LAND).isEmpty()
                || first(cell).filter(order::equals).isPresent() && !transfers(cell, Kind.BOARD).isEmpty();
    }

    private List<MoveOrder> transfers(Cell cell, Kind kind) {
        return orders.stream().filter(order -> order.goal().kind() == kind)
                .filter(order -> (kind == Kind.LAND ? origin(order) : order.destination()).equals(cell)).toList();
    }

    private boolean voyage(MoveOrder order) {
        return order.members().stream().anyMatch(id -> !world.unit(id).orElseThrow().type().canJoinGarrison());
    }

    private Cell origin(MoveOrder order) {
        return world.troops().location(order.members().iterator().next()).orElseThrow();
    }
}
