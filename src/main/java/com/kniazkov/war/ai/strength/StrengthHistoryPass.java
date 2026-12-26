package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.EnumMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;

/** P13: сравнение начала раунда только с соответствующим прошлым раундом того же наблюдателя. */
public enum StrengthHistoryPass implements Pass<PositionGraph, Map<Side, StrengthTrend>> {
    /** Чистое чтение подтверждённой истории. */
    INSTANCE;

    @Override
    public Map<Side, StrengthTrend> analyze(PositionGraph graph) {
        var view = graph.facts();
        var observer = view.observer();
        var active = active(graph);
        var result = new EnumMap<Side, StrengthTrend>(Side.class);
        if (active.contains(observer)) {
            for (var other : active) {
                if (other != observer) {
                    result.put(other, trend(graph, observer, other));
                }
            }
        }
        return Map.copyOf(result);
    }

    /**
     * Сравнивает произвольную пару оставшихся сторон по истории одного наблюдателя.
     * @param graph факты и история наблюдателя
     * @param own первый цвет
     * @param other второй цвет
     * @return динамика пары, пусто для недействующего соперника или совпадающих цветов
     */
    public Optional<StrengthTrend> compare(PositionGraph graph, Side own, Side other) {
        var active = active(graph);
        return own == other || !active.contains(own) || !active.contains(other)
                ? Optional.empty() : Optional.of(trend(graph, own, other));
    }

    private static List<Side> active(PositionGraph graph) {
        var view = graph.facts();
        return view.map().objects(MapObject.Type.CASTLE).stream().map(MapObject::origin)
                .flatMap(cell -> view.ownerAt(cell).stream()).filter(Side.class::isInstance)
                .map(Side.class::cast).distinct().toList();
    }

    private static StrengthTrend trend(PositionGraph graph, Side observer, Side other) {
        int round = graph.round();
        return new StrengthTrend(pair(graph.strengthHistory().get(Math.max(1, round - 3)), observer, other),
                pair(graph.strengthHistory().get(round), observer, other));
    }

    private static Optional<Comparison> pair(RoundStrength snapshot, Side own, Side other) {
        if (snapshot == null || !snapshot.sides().containsKey(own) || !snapshot.sides().containsKey(other)) {
            return Optional.empty();
        }
        return Optional.of(new Comparison(snapshot.round(), snapshot.sides().get(own), snapshot.sides().get(other)));
    }
}
