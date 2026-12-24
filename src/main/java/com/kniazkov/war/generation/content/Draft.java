package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.unit.UnitType;
import java.util.List;

/** Исходные воины без корабля и жребий на случай равноценных исправлений во всех вариантах. */
record Draft(Town town, List<UnitType> drawn, List<UnitType> order) {
    Draft {
        drawn = List.copyOf(drawn);
        order = List.copyOf(order);
    }
}
