package com.kniazkov.war.core.view.library;

import com.kniazkov.war.core.ruins.RuinsReward;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Objects;

/**
 * Доступные читателю сведения об охраняемых руинах.
 *
 * @param guard тип защитника
 * @param reward награда за победу
 */
public record RuinsEntry(UnitType guard, RuinsReward reward) {
    /**
     * Проверяет наличие обоих полей записи.
     *
     * @throws NullPointerException если пропущен защитник или награда
     */
    public RuinsEntry {
        Objects.requireNonNull(guard, "guard");
        Objects.requireNonNull(reward, "reward");
    }
}
