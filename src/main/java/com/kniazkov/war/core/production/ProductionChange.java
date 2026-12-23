package com.kniazkov.war.core.production;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.Optional;

/**
 * Предложение сменить заказ одного замка. До принятия решения действует прежний заказ.
 * При отказе или загрузке партии предложение просто отбрасывают.
 */
public interface ProductionChange {
    /** {@return верхняя левая клетка замка} */
    Cell castle();

    /** {@return сторона, выбирающая производство в своём замке} */
    Side owner();

    /** {@return действующий заказ с накопленным прогрессом или пустое значение} */
    Optional<ProductionOrder> current();

    /** {@return заказ после принятия решения или пустое значение для остановки} */
    Optional<ProductionOrder> requested();

    /** {@return сколько уже прошедших раундов пропадёт без учёта ускорения от бонусов} */
    default int lostRounds() {
        if (current().equals(requested())) {
            return 0;
        }
        return current().map(ProductionOrder::spentRounds).orElse(0);
    }

    /** {@return нужно ли запросить у человека подтверждение потери прогресса} */
    boolean requiresConfirmation();
}
