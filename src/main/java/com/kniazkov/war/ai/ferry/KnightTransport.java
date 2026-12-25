package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Общий алгоритм P05 и P06; корабли включаются только во втором проходе. */
final class KnightTransport {
    private final KnightJourney query;
    private final KnightDirect direct;
    private final boolean sea;

    KnightTransport(KnightJourney query, boolean sea) {
        this.query = query;
        this.sea = sea;
        direct = new KnightDirect(query.target());
    }

    KnightPlans analyze() {
        return analyze(new KnightProjection(query));
    }

    KnightPlans analyze(KnightProjection initial) {
        if (!valid(initial)) {
            return KnightPlans.empty();
        }
        var departure = initial.copy();
        if (query.departureRound() == 1) {
            departure.advance();
        }
        var baseline = direct.complete(departure, query.carrier());
        var candidates = carriers();
        if (candidates.isEmpty() || onTime(baseline, departure.round) && baseline.orElseThrow().attackReady()) {
            return new KnightPlans(baseline, Optional.empty(), Optional.empty());
        }
        var chain = new KnightChain(direct, candidates);
        var relay = chain.search(departure, query.carrier());
        var best = KnightChain.prefer(baseline, relay);
        // Подготовка в этом раунде не ускорит уже исполнимое прибытие в этом же раунде.
        var prepared = onTime(best, 0) ? Optional.<KnightSchedule>empty() : prepare(initial, candidates);
        return new KnightPlans(baseline, relay, prepared);
    }

    private static boolean onTime(Optional<KnightSchedule> plan, int round) {
        return plan.filter(schedule -> schedule.arrivalRound() == round).isPresent();
    }

    private boolean valid(KnightProjection state) {
        var owner = query.view().ownUnit(query.knight());
        var transport = query.view().ownUnit(query.carrier());
        if (owner.isEmpty() || transport.isEmpty() || !state.board.map().contains(query.target())) {
            return false;
        }
        return owner.orElseThrow().unit().type().canCarryBonuses()
                && owner.orElseThrow().cell().equals(transport.orElseThrow().cell())
                && (query.carrier().equals(query.knight()) || carrier(transport.orElseThrow().unit()));
    }

    private boolean carrier(Unit unit) {
        return unit.type().canFly() || sea && !unit.type().canJoinGarrison();
    }

    private List<UnitId> carriers() {
        var view = query.view();
        var result = new ArrayList<UnitId>();
        for (var cell : view.ownStackCells()) {
            view.ownStack(cell).orElseThrow().units().stream().filter(this::carrier)
                    .filter(unit -> unit.type().canFly() || !pendingBoarding(cell))
                    .map(Unit::id).filter(id -> !query.carrier().equals(id) && !query.excluded().contains(id))
                    .filter(id -> view.ownUnit(id).orElseThrow().order().isEmpty()).forEach(result::add);
        }
        result.sort(UnitId::compareTo);
        return List.copyOf(result);
    }

    private boolean pendingBoarding(Cell cell) {
        return query.view().ownOrders().stream().anyMatch(entry ->
                entry.order().destination().equals(cell) && (entry.order().goal().kind() == Kind.BOARD
                        || entry.order().goal().kind() == Kind.APPROACH));
    }

    private Optional<KnightSchedule> prepare(KnightProjection initial, List<UnitId> candidates) {
        var staging = initial.copy();
        var assigned = new HashSet<UnitId>();
        var best = Optional.<KnightSchedule>empty();
        for (int i = 0; i < candidates.size(); i++) {
            var choice = prepareOne(staging, candidates, assigned);
            if (choice.isEmpty()) {
                break;
            }
            var selected = choice.orElseThrow();
            staging = selected.state();
            assigned.add(selected.carrier());
            best = KnightChain.prefer(best, Optional.of(selected.schedule()));
        }
        return best;
    }

    private Optional<Prepared> prepareOne(KnightProjection staging, List<UnitId> candidates, Set<UnitId> assigned) {
        var forecast = staging.copy();
        forecast.advance();
        var search = new KnightChain(direct, candidates);
        var best = search.search(forecast, query.carrier());
        Prepared selected = null;
        for (var prep : search.preparations()) {
            if (!assigned.contains(prep.carrier())) {
                var proposal = preparation(staging, candidates, prep);
                if (proposal.isPresent() && improves(best, proposal.orElseThrow().schedule())) {
                    selected = proposal.orElseThrow();
                    best = Optional.of(selected.schedule());
                }
            }
        }
        return Optional.ofNullable(selected);
    }

    private Optional<Prepared> preparation(KnightProjection staging, List<UnitId> candidates,
                                           KnightChain.Preparation prep) {
        var ready = staging.copy();
        if (!ready.move(prep.carrier(), Set.of(prep.carrier()), prep.meeting(), true, false)) {
            return Optional.empty();
        }
        var departure = ready.copy();
        departure.advance();
        var plan = new KnightChain(direct, candidates).search(departure, query.carrier());
        return plan.map(schedule -> new Prepared(ready, prep.carrier(), schedule));
    }

    private static boolean improves(Optional<KnightSchedule> best, KnightSchedule proposal) {
        return best.isEmpty() || KnightSchedule.ORDER.compare(proposal, best.orElseThrow()) < 0;
    }

    private record Prepared(KnightProjection state, UnitId carrier, KnightSchedule schedule) {
    }
}
