package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Открытые свойства города и отдельно доступные сведения об экономике.
 * @param cell верхняя левая клетка
 * @param owner владелец, включая нейтральный
 * @param walls видимый уровень стен
 * @param products видимые возможности производства
 * @param tax налог лишь если его знание обеими сторонами установлено
 * @param order неизвестный заказ (outer empty), известная остановка (inner empty) либо известный заказ
 */
public record PresumedCastle(Cell cell, Owner owner, int walls, List<UnitType> products, OptionalInt tax,
                            Optional<Optional<ProductionOrder>> order) {
    /** Проверяет публичные свойства; не подставляет налог и прогресс вместо неизвестного. */
    public PresumedCastle {
        Objects.requireNonNull(cell, "cell");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(tax, "tax");
        Objects.requireNonNull(order, "order");
        products = List.copyOf(products);
        if (walls < 0 || walls > 9 || products.isEmpty() || tax.isPresent() && (tax.getAsInt() < 30
                || tax.getAsInt() > 40)) {
            throw new IllegalArgumentException("Недопустимые свойства предполагаемого замка");
        }
    }

    /** {@return дата последней покупки стены неизвестна по открытому осмотру} */
    public OptionalInt lastUpgradeRound() {
        return OptionalInt.empty();
    }

    /** {@return блокировка производства скрыта} */
    public Optional<Boolean> productionBlocked() {
        return Optional.empty();
    }

    /** {@return принятая в P12 оценка налога, не установленный налог} */
    public int estimatedTax() {
        return tax.orElse(35);
    }

    PresumedCastle changed(CastleChange change) {
        var nextOrder = owner == change.owner() ? order : Optional.<Optional<ProductionOrder>>of(Optional.empty());
        return new PresumedCastle(cell, change.owner(), change.walls(), products, tax, nextOrder);
    }
}
