package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import java.util.List;
import java.util.Map;

/**
 * Одна завершённая выплата, включая потребность до потерь и фактически оплаченную армию.
 * @param required исходные доходы и жалование
 * @param paid фактическое жалование уцелевших
 * @param missing первоначальная нехватка
 * @param forfeited остаток, который теряется при дефицитной выплате
 * @param losses конкретные потери
 * @param stopped заказы, чей прогресс потерян при нехватке
 */
public record CalendarPayment(Budget required, long paid, long missing, long forfeited, List<CalendarLoss> losses,
                              Map<Cell, ProductionOrder> stopped) {
    /** Фиксирует последствия выплаты. */
    public CalendarPayment {
        losses = List.copyOf(losses);
        stopped = Map.copyOf(stopped);
    }
}
