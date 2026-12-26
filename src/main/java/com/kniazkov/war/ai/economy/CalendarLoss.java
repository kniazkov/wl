package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.PayrollLoss;

/**
 * Потеря в конкретной условной ветви дезертирства.
 * @param fighter конкретный выбывший
 * @param cause причина выбытия
 */
public record CalendarLoss(CalendarFighter fighter, PayrollLoss.Cause cause) {
}
