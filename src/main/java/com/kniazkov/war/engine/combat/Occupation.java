package com.kniazkov.war.engine.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.movement.Board;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.state.March;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Занятие цели перед поиском свободного места для отступающих рыцарей. */
final class Occupation {
    private final Detachment group;
    private final Cell site;

    Occupation(Detachment group, Cell site) {
        this.group = group;
        this.site = site;
    }

    WorldState capture(WorldState world, Set<UnitId> winners, List<UnitId> saved) {
        boolean eliminated = lastCastle(world);
        var result = world;
        for (var id : saved) {
            result = eliminated ? result.troops().removeCasualty(id, site) : new March(result).detach(id);
        }
        if (group.board().castle(site)) {
            result = result.withCastleOwner(site, group.side()).troops().occupy(group.side(), site, winners);
        } else {
            var landing = winners.stream().filter(id -> world.map().waterway(site)
                    || world.unit(id).orElseThrow().type().canJoinGarrison()).collect(Collectors.toSet());
            result = new March(result).arrive(group.side(), landing, site);
        }
        if (!eliminated) {
            for (var id : saved) {
                result = retreat(result, id);
            }
        }
        return result;
    }

    private boolean lastCastle(WorldState world) {
        return group.board().castle(site) && world.castles().at(site).owner() instanceof Side defender
                && world.snapshot().deployment().castlesOf(defender).size() == 1;
    }

    private WorldState retreat(WorldState world, UnitId id) {
        var board = new Board(world);
        var knight = world.unit(id).orElseThrow();
        var defender = (Side) knight.owner();
        for (var cell : board.neighbors(site)) {
            if (board.hostile(cell, defender) || board.guarded(cell) || !board.fits(cell, 1)) {
                continue;
            }
            if (board.supports(cell, List.of(knight))) {
                return world.troops().place(id, cell);
            }
        }
        return new March(world).lose(id, site);
    }
}
