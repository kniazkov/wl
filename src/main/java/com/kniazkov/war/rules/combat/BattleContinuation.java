package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.StackSupport;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/** Завершение ветви: занятие цели, выбытие, отступление и опора исходного стека. */
final class BattleContinuation {
    private final BattleScenario scenario;
    private final DuelState state;
    private final ContinuationBoard board;
    private final List<Casualty> dead = new ArrayList<>();
    private final Map<UnitId, Cell> retreats = new HashMap<>();

    BattleContinuation(BattleScenario scenario, DuelState state) {
        this.scenario = scenario;
        this.state = state;
        board = new ContinuationBoard(scenario);
        dead.addAll(state.attack().dead());
        dead.addAll(state.defense().dead());
    }

    BattleOutcome finish() {
        var from = scenario.origin();
        var site = scenario.target().cell();
        board.set(from, BattlePlacement.remaining(scenario.board().units(from), scenario.attackers(), state.attack()));
        board.set(site, BattlePlacement.remaining(scenario.defenders(), List.of(), state.defense()));
        boolean victory = state.defense().empty();
        if (victory) {
            occupy();
        }
        var fallen = StackSupport.INSTANCE.unsupported(board.map(), board.catalog(), from, board.units(from));
        fallen.forEach(unit -> dead.add(new Casualty(unit, from)));
        board.set(from, board.units(from).stream().filter(unit -> !fallen.contains(unit)).toList());
        return outcome(victory);
    }

    private void occupy() {
        var from = scenario.origin();
        var target = scenario.target().cell();
        var arriving = board.units(from).stream().filter(unit -> scenario.selected().contains(unit.id()))
                .filter(unit -> mayLand(unit, target)).toList();
        var ids = arriving.stream().map(Unit::id).collect(Collectors.toSet());
        board.set(from, BattlePlacement.without(board.units(from), ids));
        board.set(target, List.of());
        board.capture();
        board.arrive(target, arriving);
        for (var saved : state.defense().saved()) {
            retreat(saved);
        }
    }

    private boolean mayLand(Unit unit, Cell target) {
        return unit.type().canJoinGarrison() || !board.castle(target) && board.map().waterway(target);
    }

    private void retreat(Unit knight) {
        var site = scenario.target().cell();
        var cell = scenario.target().lastCastle() ? Optional.<Cell>empty() : RetreatSite.choose(board, site, knight);
        if (cell.isEmpty()) {
            dead.add(new Casualty(knight, site));
        } else {
            var destination = board.site(cell.orElseThrow());
            board.arrive(destination, List.of(knight));
            retreats.put(knight.id(), destination);
        }
    }

    private BattleOutcome outcome(boolean victory) {
        var target = scenario.target();
        var participants = participants();
        var survivors = BattlePlacement.survivors(board, participants);
        var spent = new HashSet<UnitId>();
        state.attack().saved().forEach(unit -> spent.add(unit.id()));
        state.defense().saved().forEach(unit -> spent.add(unit.id()));
        var eliminated = victory && target.lastCastle() ? Optional.of((Side) target.owner()) : Optional.<Side>empty();
        return new BattleOutcome(victory, owner(victory), walls(victory), survivors, dead, spent,
                retreats, eliminated, state.duels());
    }

    private Set<UnitId> participants() {
        var ids = new HashSet<UnitId>();
        scenario.board().units(scenario.origin()).forEach(unit -> ids.add(unit.id()));
        scenario.defenders().forEach(unit -> ids.add(unit.id()));
        return Set.copyOf(ids);
    }

    private Optional<Owner> owner(boolean victory) {
        if (scenario.target().walls().isPresent()) {
            return Optional.of(victory ? scenario.attacker() : scenario.target().owner());
        }
        return board.units(scenario.target().cell()).stream().findFirst().map(Unit::owner);
    }

    private OptionalInt walls(boolean victory) {
        var before = scenario.target().walls();
        return victory && before.isPresent() ? OptionalInt.of(Math.max(0, before.getAsInt() - 1)) : before;
    }
}
