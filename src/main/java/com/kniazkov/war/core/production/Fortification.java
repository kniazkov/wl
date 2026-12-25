package com.kniazkov.war.core.production;

import java.util.OptionalInt;

/**
 * Состояние стен. При захвате замка дата последней покупки сохраняется.
 * @param level уровень защиты
 * @param lastUpgradeRound раунд последней покупки, ноль до первого улучшения
 */
public record Fortification(int level, int lastUpgradeRound) {
    /** Максимальный уровень стен. */
    public static final int LIMIT = 9;

    /** Проверяет уровень и дату улучшения. */
    public Fortification {
        if (level < 0 || level > LIMIT || lastUpgradeRound < 0) {
            throw new IllegalArgumentException("Недопустимый уровень укреплений или раунд покупки");
        }
    }

    /**
     * {@return цена доступной владельцу ступени без проверки казны}
     * @param round текущий раунд
     */
    public OptionalInt upgradeCost(int round) {
        if (round <= lastUpgradeRound || level == LIMIT) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(costTo(level + 1));
    }

    /**
     * {@return общая цена перехода от текущего уровня до указанного}
     * @param target уровень от текущего до максимального
     */
    public int costTo(int target) {
        if (target < level || target > LIMIT) {
            throw new IllegalArgumentException("Недоступный уровень укреплений");
        }
        return 10 * (target - level) * (level + target + 1);
    }
}
