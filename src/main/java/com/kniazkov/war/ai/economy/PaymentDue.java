package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.Budget;

/**
 * Ближайшая выплата при сохранении текущей расстановки и заказов.
 * @param round раунд
 * @param budget начисления и полное требуемое жалование
 * @param missing сколько не хватает исходя из текущего остатка
 */
public record PaymentDue(int round, Budget budget, long missing) {
}
