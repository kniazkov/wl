package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.offense.OffensiveGroup;
import com.kniazkov.war.ai.projection.PresumedFighter;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.ArrayList;
import java.util.List;

/** Лишь очевидные ограничения состава и конечной опоры, без поиска пути. */
final class StructuralSupport {
    private final PresumedPosition position;
    private final List<Unit> carriers;

    StructuralSupport(PresumedPosition position) {
        this.position = position;
        carriers = position.roster().stacks().values().stream().flatMap(List::stream).map(PresumedFighter::model)
                .filter(unit -> unit.owner() == position.actor() && unit.remainingMovement() > 0)
                .filter(unit -> unit.type().canFly() || !unit.type().canJoinGarrison()).toList();
    }

    boolean canLeave(OffensiveGroup group) {
        var units = units(group);
        if (units.size() != group.members().size()) {
            return false;
        }
        var party = new TravelParty(position.board().catalog(), units);
        return party.available(party.initial()) > 0 || carriers.stream().anyMatch(unit -> carries(unit, units));
    }

    boolean accepts(OffensiveGroup group, Cell target) {
        var units = units(group);
        var board = position.board();
        if (units.size() != group.members().size() || !canLeave(group) || group.origin().equals(target)
                || board.hostile(target, position.actor()) || board.guarded(target)
                || !board.fits(target, units.size())) {
            return false;
        }
        if (board.castle(target) && units.stream().anyMatch(unit -> !unit.type().canJoinGarrison())) {
            return false;
        }
        var party = new TravelParty(board.catalog(), units);
        // Прямой вход или возможная конечная опора после пересадки. Не проверяем достижимость носителя.
        return party.step(board.map(), target, party.initial()).filter(step -> !step.nextRound()).isPresent()
                && board.supports(target, units)
                || carriers.stream().anyMatch(unit -> supportedBy(unit, units, target));
    }

    private boolean supportedBy(Unit carrier, List<Unit> units, Cell target) {
        if (!carries(carrier, units)) {
            return false;
        }
        var board = position.board();
        if (board.map().hasGround(target)) {
            return units.stream().allMatch(unit -> unit.type().canJoinGarrison());
        }
        var combined = new ArrayList<>(units);
        if (!board.units(target).contains(carrier)) {
            combined.add(carrier);
        }
        return board.fits(target, combined.size()) && board.supports(target, combined);
    }

    private static boolean carries(Unit carrier, List<Unit> units) {
        return !units.contains(carrier) && (carrier.type().canFly() && units.size() == 1
                && units.getFirst().type().canCarryBonuses() || !carrier.type().canJoinGarrison()
                && units.size() < UnitStack.FIELD_LIMIT
                && units.stream().allMatch(unit -> unit.type().canJoinGarrison()));
    }

    private List<Unit> units(OffensiveGroup group) {
        return position.roster().stack(group.origin()).stream()
                .filter(fighter -> group.members().contains(fighter.reference())
                        && fighter.model().owner() == position.actor()).map(PresumedFighter::model).toList();
    }
}
