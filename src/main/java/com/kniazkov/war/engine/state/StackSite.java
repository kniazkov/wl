package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.stack.UnitStack;

/**
 * Место одного стека. Четыре клетки замка дают один ключ и общую границу для шага.
 *
 * @param origin клетка поля или верхняя левая клетка замка
 * @param castle признак гарнизона
 */
record StackSite(Cell origin, boolean castle) {
    static StackSite at(WorldMap map, Cell cell) {
        return map.objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.CASTLE)
                .map(object -> new StackSite(object.origin(), true))
                .orElseGet(() -> new StackSite(cell, false));
    }

    void checkStack(UnitStack stack, Ownership ownership, UnitRegistry units) {
        int capacity = castle ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT;
        if (stack.members().size() > capacity) {
            throw new IllegalArgumentException("Отряд не помещается целиком " + origin);
        }
        ownership.checkOwner(this, stack.owner());
        if (castle && stack.members().stream().anyMatch(id -> !units.require(id).type().canJoinGarrison())) {
            throw new IllegalArgumentException("Корабль нельзя разместить в замке");
        }
    }

    boolean adjacentTo(StackSite next) {
        int dx = next.origin.x() - origin.x();
        int dy = next.origin.y() - origin.y();
        return !origin.equals(next.origin)
                && dx >= -next.size() && dx <= size()
                && dy >= -next.size() && dy <= size();
    }

    private int size() {
        return castle ? MapObject.Type.CASTLE.size() : 1;
    }
}
