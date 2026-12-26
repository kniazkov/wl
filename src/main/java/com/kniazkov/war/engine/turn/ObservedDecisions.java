package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.rules.movement.ObservedRetreat;
import java.util.List;

/** Классифицирует только исполненные, видимые решения. Скрытый маршрут и запасы очков не используются. */
final class ObservedDecisions {
    private ObservedDecisions() {
    }

    static GameState encounter(GameState game, Detachment group, Cell target) {
        var board = group.board();
        if (board.guarded(target)) {
            return record(game, group.side(), HabitAction.EXPLORE, HabitContext.RUINS);
        }
        return board.castle(target)
                ? record(game, group.side(), HabitAction.ASSAULT, HabitContext.CASTLE)
                : record(game, group.side(), HabitAction.ATTACK, HabitContext.FIELD);
    }

    static GameState journey(GameState before, GameState after, Detachment group, long sequence, List<Cell> steps) {
        if (steps.isEmpty() || before.snapshot().habits().containsMarch(group.side(), sequence)) {
            return after;
        }
        var retreat = ObservedRetreat.classify(group.board(), group.side(), group.origin(),
                group.units(), steps.getFirst());
        var context = retreat.orElse(HabitContext.TRAVEL);
        var event = new Observation(group.side(), retreat.isPresent() ? HabitAction.RETREAT : HabitAction.MARCH,
                context, before.turn().round());
        return march(after, before, event, sequence);
    }

    static GameState transfer(GameState before, GameState after, Side actor, long sequence) {
        if (before.snapshot().habits().containsMarch(actor, sequence)) {
            return after;
        }
        var event = new Observation(actor, HabitAction.MARCH, HabitContext.TRAVEL, before.turn().round());
        return march(after, before, event, sequence);
    }

    private static GameState march(GameState after, GameState before, Observation event, long sequence) {
        var observed = record(after, event, before);
        var state = observed.snapshot();
        var history = state.habits().markMarch(event.opponent(), sequence, state.world());
        return observed.withHistory(state.fronts(), history);
    }

    static GameState record(GameState game, Side actor, HabitAction action, HabitContext context) {
        return record(game, new Observation(actor, action, context, game.turn().round()), game);
    }

    private static GameState record(GameState after, Observation event, GameState before) {
        var current = after.snapshot();
        var active = before.world().snapshot().deployment().castleOwners();
        return after.withHistory(current.fronts(), current.habits().record(event, active));
    }

}
