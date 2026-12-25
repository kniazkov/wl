package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.MovementAllowance;
import java.util.List;

/** Восстанавливает очки по составу каждого стека после дезертирства и до найма. */
final class MovementReset {
    private MovementReset() {
    }

    static WorldState apply(WorldState world) {
        WorldState updated = world;
        var deployment = world.snapshot().deployment();
        for (Side side : Side.values()) {
            if (!deployment.castleOwners().contains(side)) {
                continue;
            }
            for (Cell cell : deployment.stacksOf(side)) {
                var members = world.troops().stackAt(cell).orElseThrow().members();
                updated = resetStack(updated, members);
            }
        }
        return updated;
    }

    private static WorldState resetStack(WorldState world, List<UnitId> members) {
        boolean doubled = MovementAllowance.doubled(members.stream()
                .map(id -> world.unit(id).orElseThrow()).toList());
        WorldState updated = world;
        for (UnitId id : members) {
            Unit unit = world.unit(id).orElseThrow();
            int points = MovementAllowance.full(unit, doubled);
            updated = updated.withRemainingMovement(id, points);
        }
        return updated;
    }
}
