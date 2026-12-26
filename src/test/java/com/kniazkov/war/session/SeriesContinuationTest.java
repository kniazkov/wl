package com.kniazkov.war.session;

import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.series.SeriesNode;
import com.kniazkov.war.ai.series.SeriesPass;
import com.kniazkov.war.ai.series.SeriesQuery;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.StrikeSeriesTest.model;
import static com.kniazkov.war.session.StrikeSeriesTest.refs;
import static com.kniazkov.war.session.StrikeSeriesTest.series;
import static com.kniazkov.war.session.StrikeSeriesTest.winMass;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Контроли для повторного участия спасённого рыцаря и числового примера ТЗ. */
final class SeriesContinuationTest {
    @Test
    void invulnerableKnightMayRetryButCannotRegainPointsAndDeadCannotReturn() {
        var source = new Cell(27, 28);
        var knight = Orders.world().troops().add(TYPES.knight(), Side.RED, source);
        var defender = knight.state().troops().add(TYPES.knight(), Side.BLUE, Orders.ENEMY);
        var base = model(Orders.start(defender.state()));
        var fighter = base.roster().stack(source).getFirst();
        // Явная условная ветвь с бонусом, не чтение приватного поля соперника.
        var withProtection = fighter.model().withBonuses(List.of(Bonus.INVULNERABILITY)).withRemainingMovement(4);
        var position = base.advance(ProjectionDelta.movement(List.of(new PlacedFighter(withProtection, source))));
        var members = Set.of(fighter.reference());
        var result = SeriesPass.INSTANCE.analyze(new SeriesQuery(position, Orders.ENEMY,
                List.of(members, members, members), Set.of())).orElseThrow();
        var loss = result.root().edges().stream().filter(edge -> !edge.outcome().battle().victory())
                .findFirst().orElseThrow();
        var survivor = loss.outcome().position().roster().fighter(fighter.reference()).orElseThrow().model();
        assertEquals(2, survivor.remainingMovement());
        assertTrue(survivor.bonuses().isEmpty());
        var next = (SeriesNode.Attack) loss.next();
        assertEquals(0, next.strike().approach().steps().getLast().remaining().get(fighter.reference()));
        var lost = next.edges().stream().filter(edge -> !edge.outcome().battle().victory())
                .findFirst().orElseThrow();
        assertEquals(SeriesNode.StopReason.UNAVAILABLE, ((SeriesNode.Stop) lost.next()).reason());
        assertTrue(lost.outcome().position().roster().fighter(fighter.reference()).isEmpty());
        var shortOfPoints = base.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(withProtection.withRemainingMovement(2), source))));
        assertTrue(SeriesPass.INSTANCE.analyze(new SeriesQuery(shortOfPoints, Orders.ENEMY,
                List.of(members, members), Set.of())).isEmpty());
    }

    @Test
    void protectedDefenderRetreatsButDoesNotBecomeAnotherTargetAfterVictory() {
        var target = new Cell(11, 10);
        var second = new Cell(11, 9);
        var first = Orders.world().troops().add(TYPES.knight(), Side.RED, Orders.FIELD);
        var reserve = first.state().troops().add(TYPES.spearman(), Side.RED, second);
        var guard = reserve.state().troops().add(TYPES.knight(), Side.BLUE, target);
        var actualWorld = guard.state().withBonuses(guard.id(), List.of(Bonus.INVULNERABILITY));
        var base = model(Orders.start(actualWorld));
        var fighter = base.roster().stack(target).getFirst();
        var protectedModel = fighter.model().withBonuses(List.of(Bonus.INVULNERABILITY));
        var position = base.advance(ProjectionDelta.movement(List.of(new PlacedFighter(protectedModel, target))));
        var result = series(position, target, Orders.FIELD, second);
        var win = result.root().edges().stream().filter(edge -> edge.outcome().battle().victory())
                .findFirst().orElseThrow();
        assertEquals(SeriesNode.StopReason.CAPTURED, ((SeriesNode.Stop) win.next()).reason());
        var retreated = win.outcome().position().roster().fighter(fighter.reference()).orElseThrow();
        assertTrue(retreated.model().bonuses().isEmpty());
        assertTrue(!target.equals(retreated.cell()));
        assertEquals(retreated.cell(), win.outcome().battle().retreats().get(retreated.model().id()));
        var unused = refs(position, second).iterator().next();
        assertEquals(TYPES.spearman().movement(), win.outcome().position().roster().fighter(unused)
                .orElseThrow().model().remainingMovement());
    }

    @Test
    void threeSiegesOfSixteenInfantryMatchTheDesignExample() {
        var target = new Cell(20, 20);
        var a = new Cell(19, 20);
        var b = new Cell(20, 19);
        var c = new Cell(22, 20);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, target)).build();
        var towns = new HashMap<>(Orders.castles());
        towns.put(target, CastleState.neutral(new CastleSpec(35, List.of(TYPES.spearman())), 4));
        var world = new WorldState(map, towns);
        for (int i = 0; i < 16; i++) {
            world = world.troops().add(TYPES.heavyInfantry(), Owner.NEUTRAL, target).state();
        }
        for (var site : List.of(a, b, c)) {
            for (int i = 0; i < 8; i++) {
                world = world.troops().add(TYPES.catapult(), Side.RED, site).state();
            }
        }
        var position = model(Orders.start(world));
        var two = series(position, target, a, b);
        var three = series(position, target, a, b, c);
        var first = two.root().strike().branches().stream().filter(branch -> branch.battle().victory())
                .map(branch -> branch.value().probability()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(new BigDecimal("5.67"), percent(first));
        assertEquals(new BigDecimal("31.12"), percent(winMass(two)));
        assertEquals(new BigDecimal("63.96"), percent(winMass(three)));
        StrikeSeriesTest.assertMass(two);
        StrikeSeriesTest.assertMass(three);
        assertEquals(16, position.roster().stack(target).size());
    }

    private static BigDecimal percent(BigDecimal value) {
        return value.multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
    }
}
