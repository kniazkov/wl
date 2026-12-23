package com.kniazkov.war.core.view;

import com.kniazkov.war.core.bonus.Bag;
import java.util.Objects;

/** Видимость общего мешка на клетке или в замке для одного наблюдателя. */
public sealed interface BagInspectionView {
    /** На месте нет мешка. */
    BagInspectionView ABSENT = Marker.ABSENT;

    /** Мешок виден, количество и состав вещей скрыты. */
    BagInspectionView HIDDEN = Marker.HIDDEN;

    /** Общие для всех позиций отметки без ссылки на мешок. */
    enum Marker implements BagInspectionView {
        /** Значка нет. */
        ABSENT,
        /** Есть только значок. */
        HIDDEN
    }

    /**
     * Содержимое доступно своему рыцарю. Сам осмотр не подбирает вещи.
     * @param bag неизменяемый мешок текущей позиции
     */
    record Opened(Bag bag) implements BagInspectionView {
        /** Проверяет наличие мешка. */
        public Opened {
            Objects.requireNonNull(bag, "bag");
        }
    }
}
