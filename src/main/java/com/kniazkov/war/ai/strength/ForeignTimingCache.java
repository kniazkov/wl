package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.ferry.AlternativePool;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.Computation;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.kniazkov.war.core.view.AssessmentProgress;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Хранит не более одного открытого состояния и восьми неизменяемых чужих моделей. */
final class ForeignTimingCache {
    private final EnumMap<Side, List<FighterTiming>> foreign = new EnumMap<>(Side.class);
    private WorldMap map;
    private UUID session;
    private PublicArmyFacts facts;
    private long hits;
    private long misses;

    ArmyStrengthInput capture(PositionGraph graph) {
        return capture(graph, AssessmentProgress.IGNORE);
    }

    ArmyStrengthInput capture(PositionGraph graph, Consumer<AssessmentProgress> progress) {
        return capture(graph, progress, Optional.empty());
    }

    ArmyStrengthInput capture(PositionGraph graph, Consumer<AssessmentProgress> progress,
                              Optional<AlternativePool> pool) {
        prepare(graph);
        var timing = new ArmyTimings(graph.facts(), pool);
        return timing.capture(ArmyStrengthInput.DEFAULT_HALF_LIFE, (side, rows) ->
                side == graph.facts().observer() ? timing.capture(side, rows) : foreign(side, timing, rows),
                progress);
    }

    private void prepare(PositionGraph graph) {
        Computation.checkpoint();
        var view = graph.facts();
        var signature = PublicArmyFacts.capture(view);
        if (map != view.map() || !graph.key().session().equals(session) || !signature.equals(facts)) {
            clear();
            map = view.map();
            session = graph.key().session();
            facts = signature;
        }
    }

    private List<FighterTiming> foreign(Side side, ArmyTimings timing, IntConsumer progress) {
        var saved = foreign.get(side);
        if (saved != null) {
            hits++;
            progress.accept(saved.size());
            return saved;
        }
        misses++;
        var calculated = timing.capture(side, progress);
        Computation.checkpoint();
        // Чужая модель не должна содержать даже одного постоянного номера.
        if (calculated.stream().anyMatch(fighter -> !(fighter.fighter() instanceof FighterRef.Visible))) {
            throw new IllegalStateException("В чужой модели появился собственный боец");
        }
        foreign.put(side, calculated);
        return calculated;
    }

    void clear() {
        foreign.clear();
        map = null;
        session = null;
        facts = null;
    }

    int size() {
        return foreign.size();
    }

    long hits() {
        return hits;
    }

    long misses() {
        return misses;
    }
}
