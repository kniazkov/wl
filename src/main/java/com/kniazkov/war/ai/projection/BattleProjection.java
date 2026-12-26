package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.BattleOutcome;
import com.kniazkov.war.rules.combat.BattleScenario;
import com.kniazkov.war.rules.combat.BattleTarget;
import com.kniazkov.war.rules.combat.Casualty;
import com.kniazkov.war.rules.combat.PlacedFighter;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Перенос одного уже рассчитанного P10 исхода; сам не выбирает и не выполняет атаки. */
final class BattleProjection {
    private BattleProjection() {
    }

    static ProjectionDelta delta(PresumedPosition position, BattleScenario scenario, BattleOutcome outcome) {
        if (!position.board().equals(scenario.board()) || scenario.attacker() != position.actor()) {
            throw new IllegalArgumentException("Исход боя другой предполагаемой позиции");
        }
        Set<UnitId> removed = outcome.casualties().stream().map(Casualty::unit).map(Unit::id)
                .collect(Collectors.toCollection(HashSet::new));
        checkParticipants(scenario, outcome, removed);
        checkElimination(scenario.target(), outcome);
        checkCastle(scenario, outcome);
        var bags = new HashSet<Cell>();
        outcome.casualties().forEach(casualty -> {
            var original = position.roster().fighter(casualty.unit().id()).orElseThrow().model();
            if (original.type() != casualty.unit().type() || original.owner() != casualty.unit().owner()
                    || casualty.unit().remainingMovement() > original.remainingMovement()) {
                throw new IllegalArgumentException("Потеря не соответствует локальной модели бойца");
            }
            drop(position, casualty.unit(), casualty.cell(), bags);
        });
        outcome.eliminated().ifPresent(side -> position.roster().stacks().values().stream().flatMap(List::stream)
                .filter(fighter -> fighter.model().owner() == side)
                .filter(fighter -> removed.add(fighter.model().id()))
                .forEach(fighter -> drop(position, fighter.model(), fighter.cell(), bags)));
        var town = scenario.target().cell();
        var castles = outcome.walls().isPresent() ? Map.of(town, new CastleChange(outcome.owner().orElseThrow(),
                outcome.walls().orElseThrow())) : Map.<Cell, CastleChange>of();
        return new ProjectionDelta(outcome.survivors(), removed, castles, bags, Set.of(), Set.of());
    }

    private static void checkParticipants(BattleScenario scenario, BattleOutcome outcome, Set<UnitId> removed) {
        var target = scenario.target();
        var expected = Stream.concat(scenario.board().units(scenario.origin()).stream(),
                scenario.board().units(target.cell()).stream()).map(Unit::id).collect(Collectors.toSet());
        var survivors = outcome.survivors().stream().map(PlacedFighter::unit).map(Unit::id)
                .collect(Collectors.toSet());
        var accounted = new HashSet<>(removed);
        accounted.addAll(survivors);
        if (accounted.size() != removed.size() + survivors.size() || !expected.equals(accounted)
                || removed.size() != outcome.casualties().size() || survivors.size() != outcome.survivors().size()) {
            throw new IllegalArgumentException("Исход не покрывает участников именно этого удара");
        }
    }

    private static void checkElimination(BattleTarget target, BattleOutcome outcome) {
        boolean eliminates = target.lastCastle() && outcome.victory();
        if (eliminates != outcome.eliminated().isPresent()
                || outcome.eliminated().isPresent() && outcome.eliminated().orElseThrow() != target.owner()) {
            throw new IllegalArgumentException("Выбытие не соответствует цели или исходу боя");
        }
    }

    private static void checkCastle(BattleScenario scenario, BattleOutcome outcome) {
        var target = scenario.target();
        if (outcome.walls().isPresent() != target.walls().isPresent()) {
            throw new IllegalArgumentException("Исход изменил вид цели");
        }
        if (target.walls().isPresent()) {
            int walls = target.walls().orElseThrow();
            int expected = outcome.victory() ? Math.max(0, walls - 1) : walls;
            var owner = outcome.victory() ? scenario.attacker() : target.owner();
            if (outcome.walls().orElseThrow() != expected || outcome.owner().orElseThrow() != owner) {
                throw new IllegalArgumentException("Укрепления или владелец не соответствуют исходу");
            }
        }
    }

    private static void drop(PresumedPosition position, Unit unit, Cell cell, Set<Cell> bags) {
        if (!unit.bonuses().isEmpty() && position.map().hasGround(cell)) {
            bags.add(position.site(cell));
        }
    }
}
