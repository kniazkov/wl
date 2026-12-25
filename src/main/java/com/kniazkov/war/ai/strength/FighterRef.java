package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Comparator;
import java.util.Objects;

/** Ссылка на одного бойца в оценке P08: постоянная только для собственного воина. */
public sealed interface FighterRef {
    /** Детерминированный порядок суммирования вкладов. */
    Comparator<FighterRef> ORDER = Comparator.comparing(FighterRef::own).reversed()
            .thenComparing(FighterRef::site, Cell.ROW_ORDER).thenComparingLong(FighterRef::number)
            .thenComparing(FighterRef::code);

    /**
     * Известный номер собственного воина.
     * @param id постоянный номер в партии
     */
    record Own(UnitId id) implements FighterRef {
        /** Проверяет наличие номера. */
        public Own {
            Objects.requireNonNull(id, "id");
        }
    }

    /**
     * Номер видимого значка в одном снимке. Это не идентификатор противника в партии.
     * @param cell клетка поля или верхняя левая клетка гарнизона
     * @param slot индекс значка с нуля в видимом составе
     * @param type видимый тип
     */
    record Visible(Cell cell, int slot, UnitType type) implements FighterRef {
        /** Проверяет неизменяемую ссылку на значок. */
        public Visible {
            Objects.requireNonNull(cell, "cell");
            Objects.requireNonNull(type, "type");
            if (slot < 0) {
                throw new IllegalArgumentException("Отрицательный индекс значка");
            }
        }
    }

    private boolean own() {
        return this instanceof Own;
    }

    private long number() {
        return this instanceof Own known ? known.id().value() : ((Visible) this).slot();
    }

    private Cell site() {
        return this instanceof Visible visible ? visible.cell() : new Cell(0, 0);
    }

    private String code() {
        return this instanceof Visible visible ? visible.type().code() : "";
    }
}
