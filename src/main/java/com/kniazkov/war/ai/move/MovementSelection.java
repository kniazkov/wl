package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.projection.PresumedFighter;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Проверка принадлежности, co-location и ограничения состава до маршрута. */
final class MovementSelection {
    private MovementSelection() {
    }

    static Optional<Cell> origin(PresumedPosition position, Set<FighterRef> members, Set<FighterRef> excluded) {
        if (members.isEmpty() || members.size() > UnitStack.FIELD_LIMIT
                || !Collections.disjoint(members, excluded) || !position.active().contains(position.actor())) {
            return Optional.empty();
        }
        var fighters = members.stream().map(position.roster()::fighter).flatMap(Optional::stream).toList();
        if (fighters.size() != members.size() || !oneStack(position, fighters)) {
            return Optional.empty();
        }
        return Optional.of(fighters.getFirst().cell());
    }

    private static boolean oneStack(PresumedPosition position, List<PresumedFighter> fighters) {
        var origin = fighters.getFirst().cell();
        return fighters.stream().allMatch(fighter -> fighter.model().owner() == position.actor()
                && fighter.cell().equals(origin));
    }
}
