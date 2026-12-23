package com.kniazkov.war.core.setup.ruins;

import com.kniazkov.war.core.ruins.RuinsReward;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Objects;

/**
 * Постоянные данные одной клетки руин. Защитник использует базовую силу своего типа и не занимает
 * места в реестре воинов. После неудачной попытки сохраняются тот же защитник и та же награда.
 *
 * @param guard тип единственного защитника
 * @param reward награда за победу
 */
public record RuinsSpec(UnitType guard, RuinsReward reward) {
    /**
     * Проверяет совместимость защитника с наградой при генерации и восстановлении партии.
     *
     * @throws IllegalArgumentException если тип защитника или сочетание с наградой недопустимы
     * @throws NullPointerException если защитник или награда не заданы
     */
    public RuinsSpec {
        Objects.requireNonNull(reward, "reward").checkGuard(guard);
    }
}
