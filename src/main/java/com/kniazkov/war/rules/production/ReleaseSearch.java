package com.kniazkov.war.rules.production;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Поиск для одного замка. Очерёдность кандидатов задают кольца, длина пути на неё не влияет.
 */
final class ReleaseSearch {
    private final ReleaseOccupancy occupied;
    private final ReleaseRequest request;
    private final WorldMap map;
    private final MovementProfile profile;

    ReleaseSearch(ReleaseOccupancy occupied, ReleaseRequest request) {
        this.occupied = occupied;
        this.request = request;
        map = occupied.map();
        profile = profileOf(request.type());
    }

    Optional<Cell> find(MapObject castle) {
        Cell id = castle.origin();
        if (profile != MovementProfile.SHIP && occupied.countAt(id) < UnitStack.CASTLE_LIMIT) {
            return Optional.of(id);
        }
        Iterable<Cell> exits = profile == MovementProfile.SHIP ? map.shipExits(id) : map.ring(castle, 1);
        var starts = new ArrayList<Cell>();
        for (Cell cell : exits) {
            if (passable(cell)) {
                if (hasRoom(cell)) {
                    return Optional.of(cell);
                }
                starts.add(cell);
            }
        }
        return starts.isEmpty() ? Optional.empty() : beyondWalls(castle, starts);
    }

    private Optional<Cell> beyondWalls(MapObject castle, List<Cell> starts) {
        var reachable = new ReachableCells(map, castle.origin(), starts, this::passable);
        for (int distance = 2; distance < map.size() && reachable.mayReach(distance); distance++) {
            for (Cell cell : map.ring(castle, distance)) {
                if (reachable.contains(cell) && hasRoom(cell)) {
                    return Optional.of(cell);
                }
            }
        }
        return Optional.empty();
    }

    private boolean passable(Cell cell) {
        if (profile.entryCost(map, cell).isEmpty() || !occupied.openTo(cell, request.side())) {
            return false;
        }
        return map.objectAt(cell).filter(object -> object.type() == MapObject.Type.RUINS).isEmpty()
                || occupied.ruinsTaken(cell);
    }

    private boolean hasRoom(Cell cell) {
        return map.objectAt(cell).filter(object -> object.type() == MapObject.Type.CASTLE).isEmpty()
                && occupied.countAt(cell) < UnitStack.FIELD_LIMIT;
    }

    private static MovementProfile profileOf(UnitType type) {
        if (!type.canJoinGarrison()) {
            return MovementProfile.SHIP;
        }
        return type.canFly() ? MovementProfile.FLIGHT : MovementProfile.LAND;
    }
}
