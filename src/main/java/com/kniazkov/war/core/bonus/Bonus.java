package com.kniazkov.war.core.bonus;

/**
 * Виды бонусов рыцаря. Каждому экземпляру в инвентаре соответствует одна запись в списке.
 */
public enum Bonus {
    /** Полёт. */
    FLIGHT(7),
    /** Передвижение. */
    MOVEMENT(6),
    /** Командование +1. */
    COMMAND_1(1),
    /** Командование +2. */
    COMMAND_2(2),
    /** Командование +3. */
    COMMAND_3(3),
    /** Командование +4. */
    COMMAND_4(4),
    /** Производство. */
    PRODUCTION(3),
    /** Защита +1. */
    DEFENSE_1(1),
    /** Защита +2. */
    DEFENSE_2(2),
    /** Защита +3. */
    DEFENSE_3(3),
    /** Защита +4. */
    DEFENSE_4(4),
    /** Защита +5. */
    DEFENSE_5(5),
    /** Неуязвимость. */
    INVULNERABILITY(5);

    private final int value;

    Bonus(int value) {
        this.value = value;
    }

    /** {@return прибавка к командованию в бою и при обследовании руин} */
    public int command() {
        return switch (this) {
            case COMMAND_1, COMMAND_2, COMMAND_3, COMMAND_4 -> value;
            default -> 0;
        };
    }

    /** {@return прибавка к защите своего замка} */
    public int defense() {
        return switch (this) {
            case DEFENSE_1, DEFENSE_2, DEFENSE_3, DEFENSE_4, DEFENSE_5 -> value;
            default -> 0;
        };
    }

    /** {@return ценность одного экземпляра при определении порядка рыцарей в стеке} */
    public int value() {
        return value;
    }
}
