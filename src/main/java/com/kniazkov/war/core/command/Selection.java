package com.kniazkov.war.core.command;

import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Set;

/** Границы одного выделения общие для всех приказов отряду. */
final class Selection {
    private Selection() {
    }

    static Set<UnitId> copy(Set<UnitId> units) {
        var selected = Set.copyOf(units);
        if (selected.isEmpty() || selected.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Недопустимое число выбранных воинов " + selected.size());
        }
        return selected;
    }
}
