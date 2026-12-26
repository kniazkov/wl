package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.defense.ThreatPass;
import com.kniazkov.war.ai.defense.ThreatQuery;
import com.kniazkov.war.ai.defense.ThreatResult;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.move.PresumedMove;
import com.kniazkov.war.ai.projection.PresumedFighter;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.response.HabitPattern;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.rules.movement.ObservedRetreat;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.sites.SiteArrival;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Повторная классификация подтверждённого перехода, не меняющая его физического ключа. */
final class PeacefulMetadata {
    private final PeacefulAction action;
    private final PresumedPosition position;
    private final PresumedMove move;
    private final TurnMoment arrival;
    private final List<ThreatResult> threats;

    PeacefulMetadata(PeacefulAction action, PresumedPosition position, PresumedMove move, TurnMoment arrival) {
        this.action = action;
        this.position = position;
        this.move = move;
        this.arrival = arrival;
        var candidates = action.threats().stream().filter(item -> item.target().equals(action.target())
                || item.target().equals(action.group().origin())).map(this::current).toList();
        threats = ThreatPass.INSTANCE.analyze(new ThreatQuery(position, candidates, candidates.size()));
    }

    private ThreatCandidate current(ThreatCandidate candidate) {
        // После боя противник мог потерять участников или оказаться в другом месте.
        var places = candidate.members().stream().flatMap(ref -> position.roster().fighter(ref).stream())
                .map(fighter -> fighter.cell()).distinct().toList();
        return places.size() == 1 ? new ThreatCandidate(candidate.attacker(), places.getFirst(), candidate.members(),
                candidate.target(), candidate.excluded()) : candidate;
    }

    List<ThreatResult> threats() {
        return threats;
    }

    Set<PeacefulReason> reasons() {
        var reasons = EnumSet.noneOf(PeacefulReason.class);
        for (var reason : action.reasons()) {
            if (current(reason)) {
                reasons.add(reason);
            }
        }
        return reasons.isEmpty() ? Set.of(PeacefulReason.MARCH) : Set.copyOf(reasons);
    }

    private boolean current(PeacefulReason reason) {
        var target = action.target();
        return switch (reason) {
            case MARCH -> true;
            case TEMPLE -> temple(target);
            case LIBRARY -> library(target);
            case ADVANCE -> advances();
            case REINFORCE -> position.ownerAt(target).orElse(null) == position.actor();
            case DEFEND -> threatened(target) || position.map().hasBridge(target)
                    || PeacefulSites.narrow(position, target);
            case RETREAT -> threatened(action.group().origin()) && !threatened(target);
        };
    }

    private boolean library(Cell target) {
        var units = move.position().roster().stack(target).stream().map(PresumedFighter::model).toList();
        return !position.knownLibrary().orElse(false) && move.position().knownLibrary().orElse(false)
                && SiteArrival.at(position.map(), target).reader(units).filter(position.actor()::equals).isPresent();
    }

    private boolean temple(Cell target) {
        if (SiteArrival.at(position.map(), target).temple().isEmpty()) {
            return false;
        }
        // Эффект уже применён при replay. Сравниваем лишь условную историю посещений;
        // отсутствие известной прежней истории не означает гарантии усиления в партии.
        return move.position().roster().stack(target).stream().anyMatch(fighter ->
                fighter.model().temples().contains(target) && position.roster().fighter(fighter.reference())
                        .filter(before -> !before.model().temples().contains(target)).isPresent());
    }

    private boolean advances() {
        return position.castles().keySet().stream().anyMatch(this::closer)
                || position.roster().stacks().keySet().stream().anyMatch(this::closer);
    }

    private boolean closer(Cell cell) {
        return position.board().hostile(cell, position.actor())
                && distance(action.target(), cell) < distance(action.group().origin(), cell);
    }

    private static int distance(Cell a, Cell b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y()));
    }

    private boolean threatened(Cell cell) {
        var next = new TurnMoment(arrival.round() + 1, arrival.side());
        return threats.stream().filter(item -> item.candidate().target().equals(cell))
                .anyMatch(item -> item.deadline().filter(time -> time.compareTo(arrival) > 0
                        && time.compareTo(next) < 0).isPresent() || item.status() == ThreatResult.Status.UNKNOWN
                        && item.start().compareTo(next) < 0);
    }

    ActionEvaluation.Available annotate(ActionEvaluation.Available available) {
        var original = available.proposal();
        var proposal = new ResponseProposal(original.key(), original.plan(), original.evaluation(), mandatory(),
                Set.of(habit()));
        return new ActionEvaluation.Available(proposal, available.branches());
    }

    private Set<Cell> mandatory() {
        var target = action.target();
        return position.castles().containsKey(target) && position.ownerAt(target).orElseThrow() == position.actor()
                && position.castles().values().stream().filter(item -> item.owner() == position.actor()).count() == 1
                ? Set.of(target) : Set.of();
    }

    private HabitPattern habit() {
        var first = move.steps().getFirst();
        if (first.action() != Action.ENTER || first.path().isEmpty()) {
            return new HabitPattern(HabitAction.MARCH, HabitContext.TRAVEL);
        }
        var units = position.roster().stack(first.from()).stream()
                .filter(fighter -> first.remaining().containsKey(fighter.reference()))
                .map(fighter -> fighter.model()).toList();
        Optional<HabitContext> retreat = ObservedRetreat.classify(position.board(), position.actor(),
                first.from(), units, first.path().getFirst());
        return retreat.map(item -> new HabitPattern(HabitAction.RETREAT, item))
                .orElseGet(() -> new HabitPattern(HabitAction.MARCH, HabitContext.TRAVEL));
    }
}
