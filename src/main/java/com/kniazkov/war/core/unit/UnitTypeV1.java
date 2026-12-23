package com.kniazkov.war.core.unit;

import java.util.OptionalInt;

import static java.util.OptionalInt.empty;
import static java.util.OptionalInt.of;

/**
 * Таблица войск первой версии правил. Каждая константа является единственным
 * экземпляром соответствующего типа для всех партий этой версии.
 */
enum UnitTypeV1 implements UnitType {
    /** Копейщик. */
    SPEARMAN("spearman", 1, 3, 12, 1, of(1)),
    /** Лучник. */
    ARCHER("archer", 2, 4, 12, 2, of(1)),
    /** Тяжёлый пехотинец. */
    HEAVY_INFANTRY("heavy_infantry", 3, 5, 8, 3, of(2)),
    /** Орк с топором. */
    ORC("orc", 4, 5, 12, 4, of(2)),
    /** Волк. */
    WOLF("wolf", 5, 5, 16, 5, of(3)),
    /** Кавалерист. */
    CAVALRY("cavalry", 6, 6, 20, 8, of(4)),
    /** Пегас. */
    PEGASUS("pegasus", 7, 5, 16, 8, of(4)),
    /** Грифон. */
    GRIFFIN("griffin", 8, 6, 16, 10, of(5)),
    /** Гигант-молотобоец. */
    GIANT("giant", 9, 6, 12, 5, of(3)),
    /** Минотавр. */
    MINOTAUR("minotaur", 10, 7, 10, 7, of(4)),
    /** Катапульта. */
    CATAPULT("catapult", 11, 8, 6, 8, of(4)),
    /** Слон. */
    ELEPHANT("elephant", 12, 8, 10, 10, of(5)),
    /** Волшебник. */
    WIZARD("wizard", 13, 6, 50, 12, empty()),
    /** Чёрт. */
    DEVIL("devil", 14, 7, 16, 8, empty()),
    /** Демон. */
    DEMON("demon", 15, 8, 12, 12, empty()),
    /** Дракон. */
    DRAGON("dragon", 16, 9, 18, 20, empty()),
    /** Рыцарь. */
    KNIGHT("knight", 17, 6, 12, 8, empty()),
    /** Корабль. */
    SHIP("ship", 18, 7, 20, 40, of(10));

    private final String code;
    private final int battleOrder;
    private final int strength;
    private final int movement;
    private final int salary;
    private final OptionalInt productionTime;

    UnitTypeV1(String code, int battleOrder, int strength, int movement, int salary, OptionalInt productionTime) {
        this.code = code;
        this.battleOrder = battleOrder;
        this.strength = strength;
        this.movement = movement;
        this.salary = salary;
        this.productionTime = productionTime;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public int battleOrder() {
        return battleOrder;
    }

    @Override
    public int strength() {
        return strength;
    }

    @Override
    public int movement() {
        return movement;
    }

    @Override
    public boolean canCarryBonuses() {
        return this == KNIGHT;
    }

    @Override
    public boolean canJoinGarrison() {
        return this != SHIP;
    }

    @Override
    public boolean canFly() {
        return this == PEGASUS || this == GRIFFIN || this == DRAGON;
    }

    @Override
    public int salary() {
        return salary;
    }

    @Override
    public OptionalInt productionTime() {
        return productionTime;
    }
}
