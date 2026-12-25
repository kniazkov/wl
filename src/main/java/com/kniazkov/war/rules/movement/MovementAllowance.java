package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.Unit;
import java.util.List;

/** Общие правила запаса очков при восстановлении движения стека. */
public final class MovementAllowance {
    /** Цена атаки, исследования руин и пересадки. */
    public static final int ACTION_COST = 2;

    private MovementAllowance() {
    }

    /**
     * Проверяет общий бонус скорости на момент восстановления очков.
     * @param stack состав стека
     * @return действует ли удвоение всего стека
     */
    public static boolean doubled(List<Unit> stack) {
        return stack.stream().anyMatch(unit -> unit.bonuses().contains(Bonus.MOVEMENT));
    }

    /**
     * Восстанавливает очки в зависимости от состава стека в начале раунда.
     * @param unit воин
     * @param doubled действует ли бонус движения
     * @return полный запас
     */
    public static int full(Unit unit, boolean doubled) {
        return unit.type().movement() * (doubled ? 2 : 1);
    }
}
