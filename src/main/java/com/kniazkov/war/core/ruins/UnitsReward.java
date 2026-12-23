package com.kniazkov.war.core.ruins;

import com.kniazkov.war.core.unit.UnitType;

/**
 * Группа одного типа. Номера воинам выдаются только при фактическом размещении.
 *
 * @param type тип воинов, совпадающий с типом защитника
 * @param count число воинов в награде
 */
public record UnitsReward(UnitType type, int count) implements RuinsReward {
    /**
     * Проверяет состав группы по таблице защитников.
     *
     * @throws IllegalArgumentException если тип или численность группы недопустимы
     * @throws NullPointerException если тип не задан
     */
    public UnitsReward {
        int limit = RewardLimits.forGuard(type).maximumUnits();
        if (count < 1 || count > limit) {
            throw new IllegalArgumentException("Недопустимое число воинов типа " + type.code() + " в руинах");
        }
    }
}
