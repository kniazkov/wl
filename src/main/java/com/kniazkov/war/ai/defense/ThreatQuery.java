package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.projection.PresumedPosition;
import java.util.List;
import java.util.Objects;

/**
 * Ограниченный набор проверок P07 на одной условной расстановке.
 * @param position исходная неизменяемая ветвь
 * @param candidates проверяемые угрозы
 * @param budget число разрешённых маршрутных расчётов
 */
public record ThreatQuery(PresumedPosition position, List<ThreatCandidate> candidates, int budget) {
    /** Проверяет лимит и нормализует порядок запросов независимо от обхода источника. */
    public ThreatQuery {
        Objects.requireNonNull(position);
        candidates = candidates.stream().map(item -> canonical(position, item)).distinct()
                .sorted(ThreatCandidate.ORDER).toList();
        if (budget < 0) {
            throw new IllegalArgumentException("Отрицательный бюджет угроз");
        }
    }
    private static ThreatCandidate canonical(PresumedPosition position, ThreatCandidate item) {
        var origin = position.map().contains(item.origin()) ? position.site(item.origin()) : item.origin();
        var target = position.map().contains(item.target()) ? position.site(item.target()) : item.target();
        return new ThreatCandidate(item.attacker(), origin, item.members(), target, item.excluded());
    }
}
