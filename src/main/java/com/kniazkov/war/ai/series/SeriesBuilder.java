package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strike.SingleStrikePass;
import com.kniazkov.war.ai.strike.StrikeBranch;
import java.util.HashMap;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Обходит только конечную последовательность одной цели на изменённых позициях P10. */
final class SeriesBuilder {
    private final SeriesQuery query;
    private final HashMap<State, SeriesNode> cache = new HashMap<>();

    SeriesBuilder(SeriesQuery query) {
        this.query = query;
    }

    SeriesNode build(PresumedPosition position, int index) {
        var state = new State(position, index);
        var existing = cache.get(state);
        if (existing != null) {
            return existing;
        }
        var node = next(position, index);
        cache.put(state, node);
        return node;
    }

    private SeriesNode next(PresumedPosition position, int index) {
        if (!position.board().hostile(position.site(query.target()), position.actor())) {
            return new SeriesNode.Stop(position, SeriesNode.StopReason.CAPTURED);
        }
        if (index == query.waves().size()) {
            return new SeriesNode.Stop(position, SeriesNode.StopReason.FINISHED);
        }
        var strike = group(position, query.waves().get(index)).flatMap(SingleStrikePass.INSTANCE::analyze);
        if (strike.isEmpty()) {
            return new SeriesNode.Stop(position, SeriesNode.StopReason.UNAVAILABLE);
        }
        var value = strike.orElseThrow();
        var edges = value.branches().stream().map(branch -> edge(branch, index + 1)).toList();
        return new SeriesNode.Attack(value, edges);
    }

    private SeriesNode.Edge edge(StrikeBranch branch, int index) {
        var continuation = branch.battle().victory()
                ? new SeriesNode.Stop(branch.position(), SeriesNode.StopReason.CAPTURED)
                : build(branch.position(), index);
        return new SeriesNode.Edge(branch, continuation);
    }

    private Optional<ApproachQuery> group(PresumedPosition position, Set<FighterRef> intended) {
        // Ссылка погибшего остаётся в таблице. Не заменяем его другим значком и не создаём нового бойца.
        if (intended.stream().anyMatch(ref -> position.roster().local(ref).isEmpty())) {
            return Optional.empty();
        }
        var fighters = intended.stream().map(position.roster()::fighter).flatMap(Optional::stream).toList();
        if (fighters.isEmpty() || fighters.stream().anyMatch(fighter -> fighter.model().owner() != position.actor())) {
            return Optional.empty();
        }
        var origin = fighters.getFirst().cell();
        if (fighters.stream().anyMatch(fighter -> !fighter.cell().equals(origin))) {
            return Optional.empty();
        }
        var members = fighters.stream().map(fighter -> fighter.reference()).collect(Collectors.toUnmodifiableSet());
        return Optional.of(new ApproachQuery(position, origin, members, query.target(), query.excluded()));
    }

    private record State(PresumedPosition position, int index) {
    }
}
