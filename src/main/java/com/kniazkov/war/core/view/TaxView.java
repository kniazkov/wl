package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import java.util.OptionalInt;

/**
 * Налоги замков, известные одной стороне в одной позиции. Прогноз использует сведения
 * на момент начала расчёта, включая доходы ранее потерянных замков.
 */
@FunctionalInterface
public interface TaxView {
    /**
     * Возвращает точный налог, если наблюдатель хотя бы раз владел замком.
     *
     * @param cell любая клетка замка
     * @return сумма в золотых за раунд или пустое значение, если сумма неизвестна
     * @throws IllegalArgumentException если на клетке нет замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    OptionalInt knownAt(Cell cell);

    /**
     * Оценивает доход для прогноза. При неизвестном налоге берёт среднее по правилам генерации.
     *
     * @param cell любая клетка замка
     * @return известный доход или 35 золотых за раунд
     * @throws IllegalArgumentException если на клетке нет замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    default int estimateAt(Cell cell) {
        return knownAt(cell).orElse(35);
    }
}
