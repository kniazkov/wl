package com.kniazkov.war.ai.defense;

import com.kniazkov.war.core.stack.UnitStack;
import java.util.List;

/**
 * Состав одного гарнизона к моменту штурма.
 * @param deadline момент и место удара
 * @param defenders конкретные воины к этому моменту
 */
public record Garrison(AttackDeadline deadline, List<Defender> defenders) {
    /** Фиксирует защитников без кораблей, дублей и переполнения. */
    public Garrison {
        defenders = List.copyOf(defenders);
        if (defenders.size() > UnitStack.CASTLE_LIMIT
                || defenders.stream().anyMatch(unit -> !unit.type().canJoinGarrison())
                || defenders.stream().map(Defender::fighter).distinct().count()
                != defenders.size()) {
            throw new IllegalArgumentException("Неверный состав гарнизона");
        }
    }

    /** {@return число свободных мест в гарнизоне} */
    public int free() {
        return UnitStack.CASTLE_LIMIT - defenders.size();
    }
}
