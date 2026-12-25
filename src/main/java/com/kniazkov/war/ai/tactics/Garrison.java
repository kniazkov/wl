package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.rules.combat.BattleLine;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/** Защитники в замке к возможным срокам удара. Один объект соответствует одному варианту подкрепления. */
final class Garrison {
    private final List<List<Unit>> stages = new ArrayList<>();
    private final Map<Stage, BattleLine> formations = new HashMap<>();

    Garrison(Side side, OwnCastleView town, List<Unit> guards) {
        this(side, guards, town.order().filter(item -> item.type().canJoinGarrison())
                .map(item -> Training.of(item, Treasury.bonuses(guards))));
    }

    Garrison(Side side, List<Unit> guards, Optional<Training> schedule) {
        var army = new ArrayList<>(guards);
        stages.add(List.copyOf(army));
        if (schedule.isEmpty()) {
            return;
        }
        var training = schedule.orElseThrow();
        for (int delay = 1; delay <= 2 && army.size() < UnitStack.CASTLE_LIMIT; delay++) {
            if (training.count(delay) > training.count(delay - 1)) {
                // Условный номер нужен только для сортировки прогноза. В реестре партии воин не создаётся.
                army.add(new Unit(new UnitId(Long.MAX_VALUE - 2 + delay), training.type(), side));
            }
            stages.add(List.copyOf(army));
        }
    }

    BattleLine at(int releases, int walls) {
        int stage = Math.min(releases, stages.size() - 1);
        return formations.computeIfAbsent(new Stage(stage, walls), key ->
                BattleLine.own(stages.get(stage), OptionalInt.of(walls)));
    }

    private record Stage(int releases, int walls) {
    }
}
