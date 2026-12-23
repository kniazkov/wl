package com.kniazkov.war.core.turn;

import com.kniazkov.war.core.production.ReleaseRequest;
import java.util.Objects;

/**
 * Не закрытое игроком сообщение замка. После срыва сведения о заказе в самом замке уже отсутствуют.
 *
 * @param kind причина показа
 * @param request сторона, замок и тип войск на момент проверки
 */
public record ProductionNotice(Kind kind, ReleaseRequest request) {
    /** Два разных последствия нехватки места. */
    public enum Kind {
        /** В предстоящем выпуске может не хватить места. */
        WARNING,
        /** При завершении прошлого раунда место не нашлось и заказ сгорел. */
        FAILURE
    }

    /** Проверяет наличие причины и данных заказа. */
    public ProductionNotice {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(request, "request");
    }
}
