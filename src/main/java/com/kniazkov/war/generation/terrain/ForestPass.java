package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Cell;

/**
 * Лес в одноклеточном разрыве хребта. После проведения дорог нужно перепроверить преимущество лучника.
 * @param center клетка леса между двумя горами
 * @param first контрольная клетка с одной стороны хребта
 * @param second контрольная клетка с противоположной стороны
 */
public record ForestPass(Cell center, Cell first, Cell second) {
}
