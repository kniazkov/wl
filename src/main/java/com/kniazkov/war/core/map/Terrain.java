package com.kniazkov.war.core.map;

/**
 * Исходная местность под дорогами, мостами и неподвижными объектами.
 */
public enum Terrain {
    /** Равнина. */
    PLAIN,
    /** Лес. */
    FOREST,
    /** Холмы. */
    HILLS,
    /** Болото. */
    SWAMP,
    /** Горы. */
    MOUNTAINS,
    /** Открытая вода моря или озера. */
    WATER,
    /** Русло реки, в том числе под мостом. */
    RIVER;

    /**
     * Принадлежность к водоёму для расчёта площади и судоходных путей.
     *
     * @return истина для моря, озера и реки
     */
    public boolean water() {
        return this == WATER || this == RIVER;
    }
}
