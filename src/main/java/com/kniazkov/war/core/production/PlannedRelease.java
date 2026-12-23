package com.kniazkov.war.core.production;

import com.kniazkov.war.core.map.Cell;
import java.util.Objects;
import java.util.Optional;

/**
 * Результат поиска места для одного заказа с учётом всех предыдущих выпусков.
 *
 * @param request чей замок и кого выпускает
 * @param destination верхняя левая клетка своего замка, клетка поля или пустое значение при срыве
 */
public record PlannedRelease(ReleaseRequest request, Optional<Cell> destination) {
    /**
     * Проверяет наличие заказа и результата поиска.
     *
     * @throws NullPointerException если отсутствует обязательное поле
     */
    public PlannedRelease {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(destination, "destination");
    }

    /** {@return истина, если для нового воина или корабля нет места} */
    public boolean blocked() {
        return destination.isEmpty();
    }
}
