package com.kniazkov.war.core.ruins;

import com.kniazkov.war.core.bonus.Bonus;
import java.util.Objects;

/**
 * Один бонус для рыцаря, победившего защитника.
 *
 * @param bonus вид бонуса
 */
public record BonusReward(Bonus bonus) implements RuinsReward {
    /**
     * Проверяет наличие бонуса.
     *
     * @throws NullPointerException если вид бонуса не задан
     */
    public BonusReward {
        Objects.requireNonNull(bonus, "bonus");
    }
}
