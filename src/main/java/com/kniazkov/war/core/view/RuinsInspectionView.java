package com.kniazkov.war.core.view;

import com.kniazkov.war.core.view.library.RuinsEntry;
import java.util.Objects;

/** Состояние руин и доступные одной стороне сведения об их защитнике и награде. */
public sealed interface RuinsInspectionView {
    /** Руины охраняются, но у стороны нет доступа к справочнику. */
    RuinsInspectionView UNKNOWN = Marker.UNKNOWN;

    /** Руины взяты. Запись справочника больше недоступна всем сторонам. */
    RuinsInspectionView TAKEN = Marker.TAKEN;

    /** Общие для всех позиций отметки без ссылки на защитника и награду. */
    enum Marker implements RuinsInspectionView {
        /** Охраняемые руины без доступной записи. */
        UNKNOWN,
        /** Взятые руины. */
        TAKEN
    }

    /**
     * Охраняемые руины после посещения библиотеки рыцарем этой стороны.
     * @param entry исходная запись о защитнике и награде
     */
    record Known(RuinsEntry entry) implements RuinsInspectionView {
        /** Проверяет наличие записи справочника. */
        public Known {
            Objects.requireNonNull(entry, "entry");
        }
    }
}
