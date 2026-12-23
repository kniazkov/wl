package com.kniazkov.war.core.economy;

import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Objects;

/**
 * Одна потеря для общей сводки после выплаты жалования.
 *
 * @param id постоянный номер выбывшего воина
 * @param type тип для подсчёта потерь
 * @param cause непосредственная причина выбытия
 */
public record PayrollLoss(UnitId id, UnitType type, Cause cause) {
    /** Проверяет наличие всех данных для сводки. */
    public PayrollLoss {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(cause, "cause");
    }

    /** Причины выбытия при нехватке средств. */
    public enum Cause {
        /** Дезертирство из-за нехватки золота. */
        DESERTION,
        /** Гибель после ухода последнего корабля. */
        SINKING,
        /** Гибель после потери летающего спутника или бонуса полёта. */
        FALL
    }
}
