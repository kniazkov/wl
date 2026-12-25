package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.engine.movement.Board;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.ArrayList;
import java.util.List;

/** Исполняет только доступную сейчас часть рассчитанного пути, до встречи с мешком или особой целью. */
final class Journey {
    private final List<Cell> steps = new ArrayList<>();
    private final WorldState start;
    private final Detachment group;
    private final TravelParty party;

    Journey(WorldState start, Detachment group) {
        this.start = start;
        this.group = group;
        party = new TravelParty(start.rules().units(), group.units());
    }

    WorldState walk(List<Cell> path, boolean approach) {
        var points = party.initial();
        var world = start;
        int limit = approach ? path.size() - 1 : path.size();
        for (int i = 0; i < limit; i++) {
            boolean last = i == path.size() - 1;
            var target = path.get(i);
            var board = new Board(world);
            var current = world.troops().location(group.units().getFirst().id()).orElseThrow();
            var step = party.step(world.map(), target, points, board.units(current));
            if (step.isEmpty()) {
                return world.troops().cancel(group.side(), group.ids());
            }
            if (step.orElseThrow().nextRound() || !board.supports(target, group.units())) {
                break;
            }
            if (!board.fits(target, group.ids().size())) {
                return last ? world.troops().cancel(group.side(), group.ids()) : world;
            }
            points = step.orElseThrow().remaining();
            world = world.troops().recordStep(group.side(), group.units().getFirst().id());
            world = spend(world, points);
            steps.add(target);
            if (new Board(world).pickup(target, group.side(), List.of())) {
                break;
            }
        }
        return world;
    }

    List<Cell> steps() {
        return List.copyOf(steps);
    }

    private WorldState spend(WorldState world, List<Integer> points) {
        var next = world;
        for (int j = 0; j < points.size(); j++) {
            next = next.withRemainingMovement(group.units().get(j).id(), points.get(j));
        }
        return next;
    }
}
