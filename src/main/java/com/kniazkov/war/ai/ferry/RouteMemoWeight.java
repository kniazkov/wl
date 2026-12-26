package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.rules.movement.RouteForecast;
import java.util.List;

/** Консервативный вес удерживаемых ссылок и элементов коллекций, а не оценка размера JVM в байтах. */
final class RouteMemoWeight {
    private RouteMemoWeight() {
    }

    static long of(RouteMemo.Key key, RouteForecast result) {
        return keyWeight(key) + 16L + 3L * result.path().size()
                + visits(result.stops()) + visits(result.pauses())
                + result.arrival().map(RouteMemoWeight::visit).orElse(0L)
                + result.lastStep().map(step -> 8L + 6L * step.after().size()).orElse(0L);
    }

    private static long keyWeight(RouteMemo.Key key) {
        long total = 16L + 4L * key.ids().size();
        for (var stack : key.own().values()) {
            total += 8L;
            for (var unit : stack) {
                total += 12L + 4L * unit.temples().size() + 2L * unit.bonuses().size();
            }
        }
        return total;
    }

    private static long visits(List<RouteForecast.Visit> visits) {
        return visits.stream().mapToLong(RouteMemoWeight::visit).sum();
    }

    private static long visit(RouteForecast.Visit visit) {
        return 8L + 6L * visit.remaining().size();
    }
}
