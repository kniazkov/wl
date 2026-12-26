package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.strike.MaterialChanges;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Точная свёртка дерева по конечной расстановке, не по одной лишь цене потерь. */
final class SeriesMass {
    private final Map<SeriesNode, Map<PresumedPosition, Mass>> cache = new java.util.IdentityHashMap<>();

    List<SeriesOutcome> outcomes(PresumedPosition before, SeriesNode node) {
        return distribution(node).entrySet().stream().map(entry -> outcome(before, entry.getKey(), entry.getValue()))
                .toList();
    }

    private Map<PresumedPosition, Mass> distribution(SeriesNode node) {
        var existing = cache.get(node);
        if (existing != null) {
            return existing;
        }
        var result = switch (node) {
            case SeriesNode.Stop stop -> Map.of(stop.position(), new Mass(BigDecimal.ONE, EnumSet.of(stop.reason())));
            case SeriesNode.Attack attack -> combine(attack);
        };
        cache.put(node, result);
        return result;
    }

    private Map<PresumedPosition, Mass> combine(SeriesNode.Attack attack) {
        var result = new LinkedHashMap<PresumedPosition, Mass>();
        for (var edge : attack.edges()) {
            var probability = edge.outcome().value().probability();
            distribution(edge.next()).forEach((position, mass) -> result.merge(position,
                    new Mass(probability.multiply(mass.probability()), mass.reasons()), Mass::add));
        }
        return java.util.Collections.unmodifiableMap(result);
    }

    private static SeriesOutcome outcome(PresumedPosition before, PresumedPosition after, Mass mass) {
        var end = !after.active().contains(after.actor()) ? ResponseOutcome.End.LOSES
                : after.active().size() == 1 ? ResponseOutcome.End.WINS : ResponseOutcome.End.CONTINUES;
        var value = new ResponseOutcome(mass.probability(), MaterialChanges.between(before, after), end);
        return new SeriesOutcome(after, value, mass.reasons());
    }

    private record Mass(BigDecimal probability, EnumSet<SeriesNode.StopReason> reasons) {
        Mass add(Mass other) {
            var combined = reasons.clone();
            combined.addAll(other.reasons());
            return new Mass(probability.add(other.probability()), combined);
        }
    }
}
