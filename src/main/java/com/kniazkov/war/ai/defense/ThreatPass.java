package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.ferry.AssaultPass;
import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Видимые угрозы P07, на той же условной ветви, без прогноза решения другого цвета. */
public enum ThreatPass implements Pass<ThreatQuery, List<ThreatResult>> {
    /** Чистая проверка перечисленных угроз. */
    INSTANCE;

    @Override
    public List<ThreatResult> analyze(ThreatQuery query) {
        var results = new ArrayList<ThreatResult>();
        int remaining = query.budget();
        for (var candidate : query.candidates()) {
            var prepared = new PreparedThreat(query.position(), candidate);
            if (!prepared.valid()) {
                results.add(prepared.rejected(ThreatResult.Status.IMPOSSIBLE));
            } else if (remaining == 0) {
                results.add(prepared.rejected(ThreatResult.Status.OMITTED));
            } else {
                remaining--;
                results.add(prepared.analyze());
            }
        }
        return List.copyOf(results);
    }

    private record PreparedThreat(PresumedPosition position, ThreatCandidate candidate) {
        boolean valid() {
            var map = position.map();
            return position.active().contains(candidate.attacker())
                    && map.contains(candidate.origin()) && map.contains(candidate.target())
                    && position.ownerAt(candidate.target()).filter(owner -> owner != candidate.attacker()).isPresent()
                    && validMembers();
        }

        private boolean validMembers() {
            var members = candidate.members();
            return !members.isEmpty() && members.size() <= UnitStack.FIELD_LIMIT
                    && members.stream().noneMatch(candidate.excluded()::contains)
                    && members.stream().allMatch(this::atOrigin);
        }

        private boolean atOrigin(FighterRef ref) {
            return position.roster().fighter(ref).filter(fighter -> fighter.model().owner() == candidate.attacker()
                    && fighter.cell().equals(position.site(candidate.origin()))).isPresent();
        }

        private TurnMoment start() {
            int round = position.round() + (candidate.attacker().compareTo(position.actor()) < 0 ? 1 : 0);
            return new TurnMoment(round, candidate.attacker());
        }

        private Moment movement() {
            return candidate.attacker() == position.actor() ? Moment.CURRENT : Moment.FULL_TURN;
        }

        ThreatResult rejected(ThreatResult.Status status) {
            return new ThreatResult(candidate, status, start(), movement(), Optional.empty());
        }

        private Set<UnitId> local(Set<FighterRef> refs) {
            return refs.stream().flatMap(ref -> position.roster().local(ref).stream())
                    .collect(Collectors.toUnmodifiableSet());
        }

        ThreatResult analyze() {
            var view = position.inspection(candidate.attacker());
            var query = new AssaultQuery(view, candidate.origin(), local(candidate.members()), candidate.target(),
                    movement(), local(candidate.excluded()));
            var plan = AssaultPass.INSTANCE.analyze(query).best();
            // Отсутствующий путь не доказывает невозможность скрытого бонуса или иной подготовки.
            return plan.map(item -> new ThreatResult(candidate, ThreatResult.Status.POSSIBLE, start(), movement(),
                    Optional.of(item))).orElseGet(() -> rejected(ThreatResult.Status.UNKNOWN));
        }
    }
}
