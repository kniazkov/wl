package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.BattleDistribution;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.BattleOracle.compare;
import static com.kniazkov.war.session.BattleOracle.equal;
import static com.kniazkov.war.session.BattleOracle.scenario;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Точные примеры P10 и свёртка к прежнему оценщику боя. */
final class BattleDistributionTest {
    private static final Cell TARGET = new Cell(11, 10);
    private static final Cell A = new Cell(12, 10);
    private static final Cell B = new Cell(24, 10);
    private static final Cell C = new Cell(40, 40);
    private static final Cell TEMPLE = new Cell(20, 20);

    @Test
    void p101SixCatapultsKeepTheExactIndependentCaptureProbabilities() {
        for (int split : List.of(2, 3, 4, 5)) {
            var first = assault(A, split, 3);
            var second = assault(B, 6 - split, 2);
            var both = first.summary().victory().multiply(second.summary().victory());
            var expected = Map.of(2, "0.3470", 3, "0.8017", 4, "0.7646", 5, "0.2400");
            equal(expected.get(split), both.setScale(4, java.math.RoundingMode.HALF_UP));
            if (split == 5) {
                equal("1", first.summary().victory());
            }
        }
        equal("0.823320064", assault(A, 3, 3).summary().victory());
        equal("0.9737344", assault(B, 3, 2).summary().victory());
    }

    @Test
    void allTwentyFivePairsIncludeFiveTiesForTheDefender() {
        var a = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var d = a.state().troops().add(TYPES.spearman(), Side.BLUE, TARGET);
        var distribution = compare(d.state(), FIELD, TARGET, Set.of(a.id()), 1);
        equal("0.4", distribution.summary().victory());
        equal("1.8", distribution.summary().loss());
        equal("1.2", distribution.summary().damage());
        assertEquals(2, distribution.branches().size());
        fold(distribution, d.state(), Set.of(a.id()), TARGET, OptionalInt.empty());
    }

    @Test
    void p103TwoCavalryCanWinButCannotKillProtectedKnightWithAnExit() {
        var a = Orders.world().troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var b = a.state().troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var d = b.state().troops().add(TYPES.knight(), Side.BLUE, TARGET);
        var world = d.state().withBonuses(d.id(), List.of(Bonus.INVULNERABILITY));
        var distribution = compare(world, FIELD, TARGET, Set.of(a.id(), b.id()), 2);
        equal("0.856", distribution.summary().victory());
        equal("4.28", distribution.summary().damage());
        for (var branch : distribution.branches()) {
            var outcome = branch.outcome();
            assertTrue(outcome.casualties().stream().noneMatch(item -> item.unit().id().equals(d.id())));
            assertEquals(outcome.victory(), outcome.retreats().containsKey(d.id()));
            assertEquals(outcome.victory(), outcome.protectedFighters().contains(d.id()));
        }
        fold(distribution, world, Set.of(a.id(), b.id()), TARGET, OptionalInt.empty());
    }

    @Test
    void p104BlessedSpearmanFightsAfterWeakerAndEqualStrengthUsesPermanentId() {
        for (boolean strongFirst : List.of(true, false)) {
            var map = Orders.map().place(new MapObject(MapObject.Type.TEMPLE, TEMPLE)).build();
            var a = new WorldState(map, Orders.castles()).troops().add(TYPES.spearman(), Side.RED, FIELD);
            var b = a.state().troops().add(TYPES.spearman(), Side.RED, FIELD);
            var d = b.state().troops().add(TYPES.heavyInfantry(), Side.BLUE, TARGET);
            var world = d.state().withTempleVisited(strongFirst ? a.id() : b.id(), TEMPLE);
            var result = compare(world, FIELD, TARGET, Set.of(a.id(), b.id()), 2);
            equal("0.4224", result.summary().victory());
            fold(result, world, Set.of(a.id(), b.id()), TARGET, OptionalInt.empty());
            var equal = compare(d.state(), FIELD, TARGET, Set.of(a.id(), b.id()), 2);
            assertTrue(equal.branches().stream().filter(branch -> branch.outcome().casualties().stream()
                            .anyMatch(item -> item.unit().id().equals(b.id())))
                    .allMatch(branch -> branch.outcome().casualties().stream()
                            .anyMatch(item -> item.unit().id().equals(a.id()))));
        }
    }

    private static BattleDistribution assault(Cell target, int attackers, int defenders) {
        var spec = Orders.castles().get(Orders.ENEMY).spec();
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, Orders.HOME));
        var towns = new java.util.HashMap<Cell, com.kniazkov.war.engine.state.castle.CastleState>();
        towns.put(Orders.HOME, Orders.castles().get(Orders.HOME));
        for (var cell : List.of(A, B, C)) {
            map.place(new MapObject(MapObject.Type.CASTLE, cell));
            towns.put(cell, com.kniazkov.war.engine.state.castle.CastleState.starting(spec, Side.BLUE));
        }
        var world = new WorldState(map.build(), towns).economy().credit(Side.BLUE, 2000);
        for (int round = 1; round <= 3; round++) {
            world = world.castles().recordUpgrade(Side.BLUE, target, round);
        }
        var from = new Cell(target.x() - 1, target.y());
        var selected = new HashSet<UnitId>();
        for (int i = 0; i < attackers; i++) {
            var unit = world.troops().add(TYPES.catapult(), Side.RED, from);
            selected.add(unit.id());
            world = unit.state();
        }
        for (int i = 0; i < defenders; i++) {
            world = world.troops().add(TYPES.heavyInfantry(), Side.BLUE, target).state();
        }
        var distribution = BattleEstimate.distribute(scenario(world, from, target, selected));
        fold(distribution, world, selected, target, OptionalInt.of(4));
        return distribution;
    }

    private static void fold(BattleDistribution distribution, WorldState world, Set<UnitId> selected,
                             Cell target, OptionalInt walls) {
        var attackers = selected.stream().map(id -> world.unit(id).orElseThrow()).toList();
        var defenders = world.troops().stackAt(target).stream().flatMap(stack -> stack.members().stream())
                .map(id -> world.unit(id).orElseThrow()).toList();
        var old = BattleEstimate.calculate(List.of(BattleLine.own(attackers, OptionalInt.empty())),
                BattleLine.own(defenders, walls));
        equal(old.victory().toPlainString(), distribution.summary().victory());
        equal(old.loss().toPlainString(), distribution.summary().loss());
        equal(old.damage().toPlainString(), distribution.summary().damage());
        assertEquals(0, BigDecimal.ONE.compareTo(distribution.branches().stream()
                .map(BattleDistribution.Branch::probability).reduce(BigDecimal.ZERO, BigDecimal::add)));
    }
}
