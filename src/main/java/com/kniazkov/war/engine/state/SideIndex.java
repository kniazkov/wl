package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.side.Side;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Отдельный неизменяемый индекс для каждой стороны. Переход меняет страницы только одной стороны.
 *
 * @param <K> тип ключа
 * @param <V> тип значения
 * @param empty начальный индекс с выбранным способом разбиения на страницы
 * @param groups непустые индексы сторон
 */
record SideIndex<K, V>(PagedIndex<K, V> empty, Map<Side, PagedIndex<K, V>> groups) {
    SideIndex(PagedIndex<K, V> empty) {
        this(empty, Map.of());
    }

    SideIndex {
        groups = Map.copyOf(groups);
    }

    SideIndex<K, V> rebuild(Map<Side, Map<K, V>> values) {
        Map<Side, PagedIndex<K, V>> grouped = new EnumMap<>(Side.class);
        values.forEach((side, items) -> {
            if (!items.isEmpty()) {
                grouped.put(side, empty.rebuild(items));
            }
        });
        return new SideIndex<>(empty, grouped);
    }

    Stream<V> values(Side side) {
        return index(side).values();
    }

    SideIndex<K, V> put(Side side, K key, V value) {
        return replace(side, index(side).put(Set.of(key), value));
    }

    SideIndex<K, V> remove(Side side, K key) {
        return replace(side, index(side).remove(Set.of(key)));
    }

    SideIndex<K, V> without(Side side) {
        return groups.containsKey(side) ? replace(side, empty) : this;
    }

    PagedIndex<K, V> index(Side side) {
        return groups.getOrDefault(Objects.requireNonNull(side, "side"), empty);
    }

    private SideIndex<K, V> replace(Side side, PagedIndex<K, V> index) {
        Map<Side, PagedIndex<K, V>> updated = new EnumMap<>(Side.class);
        updated.putAll(groups);
        if (index.isEmpty()) {
            updated.remove(side);
        } else {
            updated.put(side, index);
        }
        return new SideIndex<>(empty, updated);
    }
}
