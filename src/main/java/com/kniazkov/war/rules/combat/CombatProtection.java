package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.Unit;
import java.util.ArrayList;

/** Расход одного экземпляра «Неуязвимости» при проигрыше поединка на суше. */
public final class CombatProtection {
    private CombatProtection() {
    }

    /**
     * Определяет, спасён ли воин от гибели в этом поединке.
     * @param unit проигравший
     * @param ground бой на суше или мосту
     * @return действует ли спасение
     */
    public static boolean saves(Unit unit, boolean ground) {
        return ground && unit.bonuses().contains(Bonus.INVULNERABILITY);
    }

    /**
     * Списывает один использованный бонус, не меняя прочих характеристик.
     * @param unit спасённый воин
     * @return воин после расхода
     */
    public static Unit consume(Unit unit) {
        var bonuses = new ArrayList<>(unit.bonuses());
        if (!bonuses.remove(Bonus.INVULNERABILITY)) {
            throw new IllegalArgumentException("У воина нет «Неуязвимости»");
        }
        return unit.withBonuses(bonuses);
    }
}
