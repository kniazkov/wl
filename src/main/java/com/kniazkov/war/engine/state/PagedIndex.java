package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.ToLongFunction;
import java.util.stream.Stream;

/**
 * Неизменяемый индекс. При групповом изменении копирует каталог один раз
 * и по одной странице на каждый затронутый диапазон ключей.
 *
 * @param <K> тип ключа
 * @param <V> тип неизменяемого значения
 */
final class PagedIndex<K, V> {
    private final ToLongFunction<K> pageNumber;
    private final Map<Long, Map<K, V>> pages;

    private PagedIndex(ToLongFunction<K> pageNumber, Map<Long, Map<K, V>> pages) {
        this.pageNumber = pageNumber;
        this.pages = Map.copyOf(pages);
    }

    /** {@return пустой индекс со страницами по 64 последовательных номера} */
    static <V> PagedIndex<UnitId, V> byUnit() {
        return new PagedIndex<>(id -> (id.value() - 1) / 64, Map.of());
    }

    /** {@return пустой индекс по номерам назначения приказов} */
    static <V> PagedIndex<Long, V> bySequence() {
        return new PagedIndex<>(number -> (number - 1) / 64, Map.of());
    }

    /** {@return пустой индекс по квадратам 8 на 8 клеток карты размером до 256 на 256} */
    static <V> PagedIndex<Cell, V> byCell() {
        return new PagedIndex<>(cell -> 32L * (cell.y() / 8) + cell.x() / 8, Map.of());
    }

    /** Строит все страницы сохранённого индекса за один обход данных. */
    PagedIndex<K, V> rebuild(Map<K, V> values) {
        Map<Long, Map<K, V>> grouped = new HashMap<>();
        values.forEach((key, value) -> grouped.computeIfAbsent(pageNumber.applyAsLong(key),
                ignored -> new HashMap<>()).put(key, value));
        grouped.replaceAll((index, page) -> Map.copyOf(page));
        return new PagedIndex<>(pageNumber, grouped);
    }

    Optional<V> find(K key) {
        return Optional.ofNullable(page(pageNumber.applyAsLong(key)).get(key));
    }

    boolean isEmpty() {
        return pages.isEmpty();
    }

    Stream<V> values() {
        return pages.values().stream().flatMap(page -> page.values().stream());
    }

    Stream<Map.Entry<K, V>> entries() {
        return pages.values().stream().flatMap(page -> page.entrySet().stream());
    }

    PagedIndex<K, V> put(Set<K> keys, V value) {
        return change(keys, Objects.requireNonNull(value, "value"));
    }

    PagedIndex<K, V> remove(Set<K> keys) {
        return change(keys, null);
    }

    private Map<K, V> page(long number) {
        return pages.getOrDefault(number, Map.of());
    }

    private PagedIndex<K, V> change(Set<K> keys, V value) {
        Map<Long, Map<K, V>> edits = new HashMap<>();
        for (K key : keys) {
            long number = pageNumber.applyAsLong(key);
            Map<K, V> edited = edits.computeIfAbsent(number, index -> new HashMap<>(page(index)));
            if (value == null) {
                edited.remove(key);
            } else {
                edited.put(key, value);
            }
        }
        Map<Long, Map<K, V>> updated = new HashMap<>(pages);
        edits.forEach((number, edited) -> {
            if (edited.isEmpty()) {
                updated.remove(number);
            } else {
                updated.put(number, Map.copyOf(edited));
            }
        });
        return new PagedIndex<>(pageNumber, updated);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PagedIndex<?, ?> index && pages.equals(index.pages);
    }

    @Override
    public int hashCode() {
        return pages.hashCode();
    }
}
