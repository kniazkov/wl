package com.kniazkov.war.session;

import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.assets.AssetValue;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strike.SingleStrikePass;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Укрепления и стоимость заказа учитываются по общим весам активов. */
final class SingleSiegeTest {
    @Test
    void defendedLastCastlePreservesBothConditionalResults() {
        var origin = new Cell(27, 28);
        var attacker = Orders.world().troops().add(TYPES.spearman(), Side.RED, origin);
        var defender = attacker.state().troops().add(TYPES.spearman(), Side.BLUE, Orders.ENEMY);
        var game = Orders.start(defender.state());
        var before = PresumedPosition.from(new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE)),
                Side.RED);
        var ref = before.roster().stack(origin).getFirst().reference();
        var strike = SingleStrikePass.INSTANCE.analyze(new ApproachQuery(before, origin, Set.of(ref),
                Orders.ENEMY, Set.of())).orElseThrow();
        assertEquals(2, strike.branches().size());
        var expected = BattleEstimate.distribute(strike.approach().battle());
        assertEquals(expected.branches().stream().map(item -> item.outcome()).toList(),
                strike.branches().stream().map(item -> item.battle()).toList());
        var town = before.castles().get(Orders.ENEMY);
        var win = strike.branches().stream().filter(branch -> branch.battle().victory()).findFirst().orElseThrow();
        var lose = strike.branches().stream().filter(branch -> !branch.battle().victory()).findFirst().orElseThrow();
        assertEquals(Map.of(Side.RED, -3.0), lose.value().changes());
        assertEquals(ResponseOutcome.End.CONTINUES, lose.value().end());
        assertEquals(town, lose.position().castles().get(Orders.ENEMY));
        assertEquals(Map.of(Side.RED, AssetValue.castle(35, 0, town.products()), Side.BLUE,
                -3 - AssetValue.castle(35, 1, town.products())), win.value().changes());
        assertEquals(ResponseOutcome.End.WINS, win.value().end());
        assertEquals(Set.of(new FighterRef.Own(defender.id())), win.lost());
        var actual = Orders.apply(game, Orders.to(Orders.ENEMY, attacker.id()));
        var matching = actual.world().unit(attacker.id()).isPresent() ? win : lose;
        assertEquals(actual.world().castles().at(Orders.ENEMY).owner(),
                matching.position().ownerAt(Orders.ENEMY).orElseThrow());
        assertEquals(actual.world().castles().at(Orders.ENEMY).fortification(),
                matching.position().castles().get(Orders.ENEMY).walls());
        assertTrue(strike.proposal().requiredTargets().contains(Orders.ENEMY));
    }

    @Test
    void foreignPermanentNumbersDoNotEnterProposalOrTheConditionalBranches() {
        var target = new Cell(11, 10);
        var defender = Orders.world().troops().add(TYPES.spearman(), Side.BLUE, target);
        var first = defender.state().troops().add(TYPES.knight(), Side.RED, Orders.FIELD);
        var second = first.state().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var reverse = defender.state().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var last = reverse.state().troops().add(TYPES.knight(), Side.RED, Orders.FIELD);
        var a = model(Orders.start(second.state()));
        var b = model(Orders.start(last.state()));
        assertEquals(a, b);
        var refs = a.roster().stack(Orders.FIELD).stream().map(fighter -> fighter.reference())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        var original = SingleStrikePass.INSTANCE.analyze(new ApproachQuery(a, Orders.FIELD, refs, target, Set.of()));
        assertTrue(original.isPresent());
        assertEquals(original,
                SingleStrikePass.INSTANCE.analyze(new ApproachQuery(b, Orders.FIELD, refs, target, Set.of())));
    }

    private static PresumedPosition model(GameState game) {
        return PresumedPosition.from(new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE)), Side.RED);
    }

    @Test
    void sharedValuesCountActualAssignedProductionDurationAndKnightBonus() {
        var order = new ProductionOrder(TYPES.cavalry(), 3, 1);
        assertEquals(4.5, AssetValue.progress(order));
        var shortened = new ProductionOrder(TYPES.cavalry(), 1, 1);
        assertEquals(3.0, AssetValue.progress(shortened));
        assertEquals(0.0, AssetValue.progress(new ProductionOrder(TYPES.cavalry())));
        assertEquals(4, AssetValue.knight(TYPES.knight(), 2));
        assertEquals(0, AssetValue.knight(TYPES.spearman(), 0));
    }
}
