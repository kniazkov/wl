package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.unit.UnitType;

/**
 * Один конкретный защитник: видимый тип, известная сила без поддержки и стен.
 * @param fighter ссылка из исходного снимка
 * @param type видимый тип
 * @param strength собственная известная или чужая базовая сила
 */
public record Defender(FighterRef fighter, UnitType type, int strength) {
}
