package com.kniazkov.war.core.ruins;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Допустимые награды для каждого типа защитника. У дракона учтены и два особых бонуса карты.
 * Ключом служит сам тип войск из каталога соответствующей версии.
 * @param minimumGold нижняя граница суммы включительно
 * @param maximumGold верхняя граница суммы включительно
 * @param maximumUnits наибольшее число воинов в одной награде
 * @param bonuses все разрешённые бонусы, включая особые
 */
public record RewardLimits(int minimumGold, int maximumGold, int maximumUnits, Set<Bonus> bonuses) {
    private static final UnitCatalog UNITS = UnitCatalog.V1;
    private static final Map<UnitType, RewardLimits> TABLE = Map.of(
            UNITS.wizard(), new RewardLimits(1000, 1499, 2, Set.of(Bonus.COMMAND_1, Bonus.DEFENSE_1)),
            UNITS.devil(), new RewardLimits(1500, 1999, 3, Set.of(Bonus.COMMAND_2, Bonus.DEFENSE_2)),
            UNITS.demon(), new RewardLimits(2000, 2499, 3, Set.of(Bonus.COMMAND_3, Bonus.DEFENSE_3, Bonus.PRODUCTION)),
            UNITS.dragon(), new RewardLimits(2500, 3000, 2, Set.of(Bonus.COMMAND_4, Bonus.DEFENSE_4, Bonus.DEFENSE_5,
                    Bonus.INVULNERABILITY, Bonus.FLIGHT, Bonus.MOVEMENT)));

    /** Закрепляет набор допустимых бонусов. */
    public RewardLimits {
        bonuses = Set.copyOf(bonuses);
    }

    /**
     * Находит общую для генерации и проверки наград строку правил.
     * @param guard тип защитника
     * @return ограничения для этого типа
     * @throws IllegalArgumentException если воин не может охранять руины
     */
    public static RewardLimits forGuard(UnitType guard) {
        RewardLimits limits = TABLE.get(Objects.requireNonNull(guard, "guard"));
        if (limits == null) {
            throw new IllegalArgumentException("Этот тип не охраняет руины " + guard.code());
        }
        return limits;
    }
}
