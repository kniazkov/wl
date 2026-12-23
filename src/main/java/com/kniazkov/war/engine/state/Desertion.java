package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.economy.PayrollLoss;
import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.rules.movement.StackSupport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Временные данные одной выплаты с нехваткой золота. До окончания всех потерь
 * промежуточные позиции остаются внутри расчёта.
 */
final class Desertion {
    private final Side side;
    private final RandomGenerator random;
    private final List<PayrollLoss> losses = new ArrayList<>();
    private final Map<UnitType, List<Unit>> candidates = new HashMap<>();
    private WorldState state;

    Desertion(WorldState state, Side side, RandomGenerator random) {
        this.state = state;
        this.side = side;
        this.random = random;
    }

    PayrollResult resolve(long shortage) {
        for (Cell cell : state.snapshot().deployment().castlesOf(side)) {
            state = state.castles().stop(side, cell);
        }
        state.economy().army(side).forEach(unit ->
                candidates.computeIfAbsent(unit.type(), key -> new ArrayList<>()).add(unit));
        long missing = shortage;
        for (UnitType type : priority()) {
            List<Unit> group = candidates.getOrDefault(type, List.of());
            while (missing > 0 && !group.isEmpty()) {
                missing -= desert(draw(group));
            }
            if (missing <= 0) {
                WorldState paid = state.economy().update(side, new SideEconomy(0, true));
                return new PayrollResult(paid.economy().review(side), losses);
            }
        }
        throw new IllegalStateException("Дефицит превышает содержание всей армии");
    }

    private List<UnitType> priority() {
        var types = state.rules().units();
        var result = new ArrayList<>(types.all());
        result.remove(types.knight());
        result.addLast(types.knight());
        return result;
    }

    private Unit draw(List<Unit> group) {
        if (group.size() > 1) {
            Collections.swap(group, random.nextInt(group.size()), group.size() - 1);
        }
        return group.removeLast();
    }

    private long desert(Unit unit) {
        Cell cell = state.snapshot().deployment().requireLocation(unit.id());
        long saved = remove(unit, cell, PayrollLoss.Cause.DESERTION);
        if (state.map().hasGround(cell)) {
            return saved;
        }
        var remaining = state.snapshot().deployment().at(cell).stream()
                .flatMap(stack -> stack.members().stream())
                .map(id -> state.unit(id).orElseThrow()).toList();
        var types = state.rules().units();
        var cause = unit.type() == types.ship() ? PayrollLoss.Cause.SINKING : PayrollLoss.Cause.FALL;
        for (Unit lost : StackSupport.INSTANCE.unsupported(state.map(), types, cell, remaining)) {
            candidates.get(lost.type()).remove(lost);
            saved += remove(lost, cell, cause);
        }
        return saved;
    }

    private int remove(Unit unit, Cell cell, PayrollLoss.Cause cause) {
        WorldSnapshot next = state.snapshot().withoutUnit(unit.id(), state.map(), Optional.of(cell));
        state = state.withSnapshot(next);
        losses.add(new PayrollLoss(unit.id(), unit.type(), cause));
        return unit.type().salary();
    }
}
