package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Objects;

/**
 * Сведения о текущем найме для одной стороны. До оплаты состав свиты скрыт.
 * После оплаты человек может только закрыть сообщение о прибытии.
 */
public sealed interface RecruitmentView extends PendingDecision {
    /**
     * Определяет место показа сообщения о найме.
     * @return верхняя левая клетка выбранного замка
     */
    Cell castle();

    /**
     * Условия для принятия решения человеком или ИИ.
     * @param castle замок найма
     * @param price сумма за всю группу
     */
    record Offer(Cell castle, int price) implements RecruitmentView {
        /** Проверяет наличие замка. */
        public Offer {
            Objects.requireNonNull(castle, "castle");
        }
    }

    /**
     * Состав оплаченной группы, включая тех, кто оказался за стенами.
     * @param castle замок найма
     * @param units значки прибывших в порядке строя
     */
    record Arrivals(Cell castle, List<UnitType> units) implements RecruitmentView {
        /** Фиксирует список только что нанятых воинов. */
        public Arrivals {
            Objects.requireNonNull(castle, "castle");
            units = List.copyOf(units);
        }
    }
}
