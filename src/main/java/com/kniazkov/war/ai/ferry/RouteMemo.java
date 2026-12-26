package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Ограниченный кеш точных маршрутов одной исходной проекции P07 и её копий. */
final class RouteMemo {
    private static final int ENTRIES = 256;
    private static final long SLOTS = 64 * 1024;
    private final int entryLimit;
    private final long slotLimit;
    private final Map<Key, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
    private long weight;
    private boolean discarded;

    RouteMemo() {
        this(ENTRIES, SLOTS);
    }

    RouteMemo(int entryLimit, long slotLimit) {
        this.entryLimit = entryLimit;
        this.slotLimit = slotLimit;
    }

    RouteForecast calculate(Key key, Supplier<RouteForecast> search) {
        Computation.checkpoint();
        var cached = find(key);
        if (cached != null) {
            Computation.checkpoint();
            return cached;
        }
        // Поиск дорогой: никакой блокировки или ожидания чужого результата при промахе.
        var result = search.get();
        Computation.checkpoint();
        remember(key, new Entry(result, RouteMemoWeight.of(key, result)));
        return result;
    }

    private synchronized RouteForecast find(Key key) {
        var entry = entries.get(key);
        return entry == null ? null : entry.result();
    }

    private synchronized void remember(Key key, Entry entry) {
        Computation.checkpoint();
        if (discarded) {
            return;
        }
        long size = entry.weight();
        if (size > slotLimit) {
            return;
        }
        var old = entries.put(key, entry);
        weight += size - (old == null ? 0 : old.weight());
        while (entries.size() > entryLimit || weight > slotLimit) {
            var eldest = entries.entrySet().iterator();
            weight -= eldest.next().getValue().weight();
            eldest.remove();
        }
    }

    synchronized int size() {
        return entries.size();
    }

    synchronized long weight() {
        return weight;
    }

    synchronized void discard() {
        // Даже при позднем ошибочном обращении к кончившемуся запросу кеш не возрождается.
        discarded = true;
        entries.clear();
        weight = 0;
    }

    /** Осмотр закреплён в корне проекции; список воинов каждого стека неизменяем и упорядочен. */
    record Key(Map<Cell, List<Unit>> own, Set<UnitId> ids, Cell target) {
        Key {
            own = Map.copyOf(own);
            ids = Set.copyOf(ids);
        }
    }

    private record Entry(RouteForecast result, long weight) {
    }
}
