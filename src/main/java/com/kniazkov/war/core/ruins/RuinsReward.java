package com.kniazkov.war.core.ruins;

import com.kniazkov.war.core.unit.UnitType;

/**
 * Одна награда, выбранная при создании руин. Содержимое мешка на той же клетке учитывается отдельно.
 */
public sealed interface RuinsReward permits GoldReward, BonusReward, UnitsReward {
    /**
     * Проверяет награду по таблице защитника.
     *
     * @param guard тип защитника руин
     * @throws IllegalArgumentException если этот тип не охраняет руины или награда ему не соответствует
     * @throws NullPointerException если тип не задан
     */
    default void checkGuard(UnitType guard) {
        RewardLimits limits = RewardLimits.forGuard(guard);
        boolean allowed = switch (this) {
            case GoldReward(int amount) -> amount >= limits.minimumGold() && amount <= limits.maximumGold();
            case BonusReward(var bonus) -> limits.bonuses().contains(bonus);
            case UnitsReward units -> units.type() == guard;
        };
        if (!allowed) {
            throw new IllegalArgumentException("Недопустимая награда для защитника " + guard.code());
        }
    }
}
