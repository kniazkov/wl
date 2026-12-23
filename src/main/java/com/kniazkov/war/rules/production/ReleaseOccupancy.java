package com.kniazkov.war.rules.production;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.ReleaseView;
import java.util.HashMap;
import java.util.Map;

/**
 * Рабочая копия занятости для одного расчёта. Хранит только уже выбранные места.
 * Первый выпуск на пустую клетку перекрывает через неё путь другим сторонам.
 */
final class ReleaseOccupancy {
    private final ReleaseView view;
    private final Map<Cell, Stack> placed = new HashMap<>();

    ReleaseOccupancy(ReleaseView view) {
        this.view = view;
    }

    WorldMap map() {
        return view.map();
    }

    boolean ruinsTaken(Cell cell) {
        return view.ruinsTaken(cell);
    }

    boolean openTo(Cell cell, Side side) {
        Stack stack = placed.get(cell);
        Owner owner = stack == null ? view.ownerAt(cell).orElse(side) : stack.owner();
        return owner == side;
    }

    int countAt(Cell cell) {
        Stack stack = placed.get(cell);
        return stack == null ? view.countAt(cell) : stack.count();
    }

    void place(Cell cell, Side side) {
        placed.put(cell, new Stack(side, countAt(cell) + 1));
    }

    /** Владение и заполненность клетки после предыдущего выпуска. */
    private record Stack(Side owner, int count) {
    }
}
