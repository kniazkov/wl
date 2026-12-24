package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.state.WorldState;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Места ожидающих решений без копий мешков и состава гарнизонов.
 * @param resume очередь продолжения после закрытия окна на маршруте
 * @param bySide непустые очереди сторон в порядке первого появления каждого места
 */
public record PendingPickups(Map<Side, List<Cell>> bySide, List<Long> resume) {
    /**
     * Создаёт очередь вне исполнения маршрута.
     * @param bySide места подбора для каждой стороны
     */
    public PendingPickups(Map<Side, List<Cell>> bySide) {
        this(bySide, List.of());
    }

    /** Нет ожидающих предложений. */
    public static final PendingPickups EMPTY = new PendingPickups(Map.of());

    /**
     * Фиксирует каждую очередь независимо от вызывающего кода.
     * @throws IllegalArgumentException если передана пустая очередь или место указано повторно
     */
    public PendingPickups {
        resume = List.copyOf(resume);
        if (Set.copyOf(resume).size() != resume.size() || resume.stream().anyMatch(id -> id < 1)) {
            throw new IllegalArgumentException("Неверная очередь продолжения движения");
        }
        var frozen = new EnumMap<Side, List<Cell>>(Side.class);
        bySide.forEach((side, cells) -> {
            var queue = List.copyOf(cells);
            if (queue.isEmpty() || Set.copyOf(queue).size() != queue.size()) {
                throw new IllegalArgumentException("Неверная очередь подбора для стороны " + side);
            }
            frozen.put(side, queue);
        });
        bySide = Map.copyOf(frozen);
    }

    /**
     * Возвращает места, ожидающие проверки, включая открытое окно.
     * @param side владелец очереди
     * @return неизменяемый список, возможно пустой
     */
    public List<Cell> queue(Side side) {
        return bySide.getOrDefault(Objects.requireNonNull(side, "side"), List.of());
    }

    PendingPickups afterEvent(WorldState world, Cell cell) {
        var bags = world.bags();
        Cell origin = bags.origin(cell);
        var owner = world.troops().ownerAt(origin).orElse(Owner.NEUTRAL);
        if (!(owner instanceof Side side) || bags.visibleTo(side, origin).isEmpty()
                || queue(side).contains(origin)) {
            return this;
        }
        var cells = new ArrayList<>(queue(side));
        cells.addLast(origin);
        return replace(side, cells);
    }

    PendingPickups forActive(Set<Side> active) {
        if (active.containsAll(bySide.keySet())) {
            return this;
        }
        var remaining = new EnumMap<>(bySide);
        remaining.keySet().retainAll(active);
        return new PendingPickups(remaining);
    }

    PendingPickups beforeOrders(WorldState world, Side side) {
        var cells = queue(side);
        int index = 0;
        while (index < cells.size() && world.bags().visibleTo(side, cells.get(index)).isEmpty()) {
            index++;
        }
        return index == 0 ? this : replace(side, cells.subList(index, cells.size()));
    }

    PendingPickups withoutFirst(Side side, Cell expected) {
        var cells = queue(side);
        if (!cells.getFirst().equals(expected)) {
            throw new IllegalStateException("Ожидается ответ для другого места подбора");
        }
        return replace(side, cells.subList(1, cells.size()));
    }

    private PendingPickups replace(Side side, List<Cell> cells) {
        var updated = new EnumMap<Side, List<Cell>>(Side.class);
        updated.putAll(bySide);
        if (cells.isEmpty()) {
            updated.remove(side);
        } else {
            updated.put(side, cells);
        }
        return updated.isEmpty() ? EMPTY : new PendingPickups(updated);
    }

    void validate(TurnState turn, Set<Side> active) {
        if (!resume.isEmpty() && turn.phase() != TurnPhase.PICKUP) {
            throw new IllegalArgumentException("Продолжение движения требует открытого окна подбора");
        }
        if (!active.containsAll(bySide.keySet())) {
            throw new IllegalArgumentException("Очередь подбора выбывшей стороны");
        }
        validateSide(turn);
    }

    private void validateSide(TurnState turn) {
        if (turn.phase().allowsPendingCastle() || turn.phase() == TurnPhase.ORDERS) {
            boolean pending = bySide.containsKey(turn.side().orElseThrow());
            if (pending != (turn.phase() == TurnPhase.PICKUP)) {
                throw new IllegalArgumentException("Очередь подбора не соответствует этапу " + turn);
            }
        }
    }

    void validateSites(WorldState world, TurnState turn) {
        var map = world.map();
        for (var cells : bySide.values()) {
            for (Cell cell : cells) {
                if (!map.contains(cell) || !map.hasGround(cell) || !world.bags().origin(cell).equals(cell)) {
                    throw new IllegalArgumentException("Неверное место подбора " + cell);
                }
            }
        }
        // Только открытое окно обязано быть доступным сейчас. Остальные места проверим в свой ход.
        if (turn.phase() == TurnPhase.PICKUP) {
            Side side = turn.side().orElseThrow();
            world.bags().pickupView(side, queue(side).getFirst());
        }
    }
}
