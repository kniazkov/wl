package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.Computation;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

/** Хранит не более одного открытого состояния и восьми неизменяемых чужих моделей. */
final class ForeignTimingCache {
    private final EnumMap<Side, List<FighterTiming>> foreign = new EnumMap<>(Side.class);
    private WorldMap map;
    private UUID session;
    private PublicArmyFacts facts;
    private long hits;
    private long misses;

    ArmyStrengthInput capture(PositionGraph graph) {
        prepare(graph);
        var timing = new ArmyTimings(graph.facts());
        return timing.capture(ArmyStrengthInput.DEFAULT_HALF_LIFE, side ->
                side == graph.facts().observer() ? timing.capture(side) : foreign(side, timing));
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

    private List<FighterTiming> foreign(Side side, ArmyTimings timing) {
        var saved = foreign.get(side);
        if (saved != null) {
            hits++;
            return saved;
        }
        misses++;
        var calculated = timing.capture(side);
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
