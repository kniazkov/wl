package com.kniazkov.war.ai.battle;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.combat.BattleDistribution;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleScenario;
import com.kniazkov.war.rules.combat.BattleTarget;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/** P10: чистое распределение по открытым сведениям P01 и конкретному гарнизону P09. */
public enum BattlePositionPass implements Pass<BattlePositionQuery, BattlePositionResult> {
    /** Не получает доступ к миру или игровому генератору. */
    INSTANCE;

    @Override
    public BattlePositionResult analyze(BattlePositionQuery query) {
        var facts = query.graph().facts();
        var roster = new ObservedRoster(facts, query.garrison(), query.graph().round());
        var board = new ObservedBattleBoard(facts, roster);
        var target = target(query, board);
        var ids = query.selected().stream().map(roster::fighter).map(Unit::id).collect(Collectors.toSet());
        var scenario = new BattleScenario(board, query.attacker(), query.origin(), ids, target);
        var distribution = BattleEstimate.distribute(scenario);
        return new BattlePositionResult(distribution.branches().stream().map(branch -> observed(roster, branch))
                .toList(), distribution.summary());
    }

    private static BattleTarget target(BattlePositionQuery query, ObservedBattleBoard board) {
        var facts = board.facts();
        var cell = query.target();
        var owner = facts.ownerAt(cell).orElseThrow();
        if (board.castle(cell) != query.garrison().isPresent()) {
            throw new IllegalArgumentException("Только для штурма необходим состав P09");
        }
        var walls = facts.ownCastle(cell).map(castle -> OptionalInt.of(castle.fortification()))
                .or(() -> facts.castle(cell).map(castle -> OptionalInt.of(castle.fortification())))
                .orElseGet(OptionalInt::empty);
        boolean last = walls.isPresent() && owner instanceof Side && facts.map().objects(MapObject.Type.CASTLE)
                .stream().filter(castle -> facts.ownerAt(castle.origin()).filter(value -> value == owner).isPresent())
                .count() == 1;
        return new BattleTarget(cell, owner, walls, last);
    }

    private static ObservedOutcome observed(ObservedRoster roster, BattleDistribution.Branch branch) {
        var result = branch.outcome();
        var survivors = result.survivors().stream().map(item -> roster.observed(item.unit(), item.cell())).toList();
        var casualties = result.casualties().stream().map(item -> roster.observed(item.unit(), item.cell())).toList();
        var spent = result.protectedFighters().stream().map(roster::reference).collect(Collectors.toSet());
        var retreats = result.retreats().entrySet().stream().collect(Collectors.toMap(
                entry -> roster.reference(entry.getKey()), java.util.Map.Entry::getValue));
        return new ObservedOutcome(branch.probability(), result.victory(), result.owner(), result.walls(), survivors,
                casualties, spent, retreats, result.eliminated(), result.duels());
    }
}
