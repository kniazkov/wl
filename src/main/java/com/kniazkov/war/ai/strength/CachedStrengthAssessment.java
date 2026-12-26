package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.Optional;

/** Оценка P12 профиля с точным переиспользованием открытых сроков P08 чужих армий. */
public final class CachedStrengthAssessment implements StrengthAssessment {
    private final ForeignTimingCache cache = new ForeignTimingCache();

    /** Создаёт отдельный анализатор с пустым кэшем для профиля. */
    public CachedStrengthAssessment() {
    }

    @Override
    public synchronized Optional<RoundStrength> assess(PlayerPosition position) {
        try {
            var graph = new PositionGraph(position);
            var army = ArmyStrengthPass.INSTANCE.analyze(cache.capture(graph));
            var score = SideStrengthPass.INSTANCE.evaluate(graph, army);
            Computation.checkpoint();
            return Optional.of(score);
        } catch (RuntimeException failure) {
            // Отменённая или неудачная оценка не оставляет частично подготовленный набор сроков.
            cache.clear();
            throw failure;
        }
    }

    /** Освобождает открытые сроки при закрытии профиля после остановки сеансов. */
    public synchronized void clear() {
        cache.clear();
    }

    int size() {
        return cache.size();
    }
}
