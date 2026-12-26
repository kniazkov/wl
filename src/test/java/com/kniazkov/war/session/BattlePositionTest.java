package com.kniazkov.war.session;

import com.kniazkov.war.ai.battle.BattlePositionPass;
import com.kniazkov.war.ai.battle.BattlePositionQuery;
import com.kniazkov.war.ai.battle.BattlePositionResult;
import com.kniazkov.war.ai.defense.DefensePass;
import com.kniazkov.war.ai.defense.DefenseQuery;
import com.kniazkov.war.ai.defense.Garrison;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.BattleOracle.equal;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P10 на той же границе наблюдения и команд, что используют игроки. */
final class BattlePositionTest {
    private static final Cell TARGET = new Cell(11, 10);

    @Test
    void p102EmptyCityWithTwoPointsIsCapturedWithoutRollsOrLossOfUnits() {
        var from = new Cell(27, 28);
        var foot = Orders.world().troops().add(TYPES.spearman(), Side.RED, from);
        var game = Orders.start(foot.state());
        game = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(foot.id(), 2), List.of());
        var graph = graph(game, Side.RED);
        var attack = DefenseFixtures.deadline(Orders.ENEMY, 1, Side.RED);
        var defense = new DefenseQuery(graph, Side.BLUE, List.of(attack), List.of());
        var garrison = DefensePass.INSTANCE.analyze(defense).baseline().garrisons().getFirst();
        var input = new BattlePositionQuery(graph, Side.RED, from, Set.of(new FighterRef.Own(foot.id())),
                Orders.ENEMY, Optional.of(garrison));
        var result = report(game, input);
        equal("1", result.estimate().victory());
        var outcome = result.branches().getFirst();
        assertEquals(1, result.branches().size());
        assertEquals(0, outcome.duels());
        assertTrue(outcome.casualties().isEmpty());
        assertEquals(0, outcome.survivors().getFirst().movement().orElseThrow());
        assertEquals(Side.BLUE, outcome.eliminated().orElseThrow());
        var actual = Orders.apply(game, Orders.to(Orders.ENEMY, foot.id()));
        assertEquals(game.snapshot().random(), actual.snapshot().random());
        assertEquals(Side.RED, actual.world().castles().at(Orders.ENEMY).owner());
        assertEquals(0, actual.world().unit(foot.id()).orElseThrow().remainingMovement());
    }

    @Test
    void visibleEnemyProtectionAndMovementDoNotChangeReportOrGameRandomness() {
        var a = Orders.world().troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var b = a.state().troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var d = b.state().troops().add(TYPES.knight(), Side.BLUE, TARGET);
        var plain = Orders.start(d.state());
        var protectedGame = Orders.start(d.state().withBonuses(d.id(), List.of(Bonus.INVULNERABILITY)));
        var hidden = protectedGame.pickups().afterEvent(Side.RED,
                protectedGame.world().withRemainingMovement(d.id(), 0), List.of());
        var selected = Set.<FighterRef>of(new FighterRef.Own(a.id()), new FighterRef.Own(b.id()));
        var first = new BattlePositionQuery(graph(plain, Side.RED), Side.RED, FIELD, selected, TARGET,
                Optional.empty());
        var second = new BattlePositionQuery(graph(hidden, Side.RED), Side.RED, FIELD, selected, TARGET,
                Optional.empty());
        var actual = play(hidden, a.id(), b.id());
        var before = hidden.snapshot().random();
        var original = report(plain, first);
        var result = report(hidden, second);
        assertEquals(original, result);
        equal("0.856", result.estimate().victory());
        assertEquals(before, hidden.snapshot().random());
        assertEquals(actual.snapshot(), play(hidden, a.id(), b.id()).snapshot());
        result.branches().forEach(branch -> branch.casualties().stream()
                .filter(unit -> unit.owner() == Side.BLUE).forEach(unit -> {
                    assertTrue(unit.fighter() instanceof FighterRef.Visible);
                    assertTrue(unit.bonuses().isEmpty());
                    assertTrue(unit.movement().isEmpty());
                }));
        var blue = new BattlePositionQuery(graph(hidden, Side.BLUE), Side.RED, FIELD, Set.of(
                new FighterRef.Visible(FIELD, 0, TYPES.cavalry()), new FighterRef.Visible(FIELD, 1, TYPES.cavalry())),
                TARGET, Optional.empty());
        var guarded = report(hidden, blue);
        equal("0.856", guarded.estimate().victory());
        assertTrue(guarded.branches().stream().noneMatch(branch -> branch.casualties().stream()
                .anyMatch(unit -> unit.fighter().equals(new FighterRef.Own(d.id())))));
    }

    @Test
    void concreteP09ReinforcementIsPartOfActualProjectedDefense() {
        var map = DefenseFixtures.map().terrain(new Cell(7, 11), Terrain.PLAIN);
        for (int x = 7; x < 15; x++) {
            map.terrain(new Cell(x, 10), Terrain.PLAIN);
        }
        var a = DefenseFixtures.world(map).troops().add(TYPES.cavalry(), Side.RED, new Cell(7, 11));
        var d = a.state().troops().add(TYPES.spearman(), Side.BLUE, DefenseFixtures.WEST);
        var r = d.state().troops().add(TYPES.spearman(), Side.BLUE, DefenseFixtures.RESERVE);
        var game = DefenseFixtures.at(r.state(), 1, Side.RED);
        var graph = graph(game, Side.RED);
        var deadline = DefenseFixtures.deadline(DefenseFixtures.WEST, 2, Side.RED);
        var reference = new FighterRef.Visible(DefenseFixtures.RESERVE, 0, TYPES.spearman());
        var reserve = new com.kniazkov.war.ai.defense.Reserve(DefenseFixtures.RESERVE, Set.of(reference));
        var defense = new DefenseQuery(graph, Side.BLUE, List.of(deadline), List.of(reserve));
        var forecast = DefensePass.INSTANCE.analyze(defense);
        var choice = forecast.options().getFirst();
        var strengthened = DefensePass.INSTANCE.variant(defense, List.of(choice)).orElseThrow().garrisons().getFirst();
        var plain = forecast.baseline().garrisons().getFirst();
        var before = attack(game, graph, a.id(), plain);
        var after = attack(game, graph, a.id(), strengthened);
        assertTrue(before.estimate().victory().compareTo(after.estimate().victory()) > 0);
        assertTrue(after.branches().stream().allMatch(branch -> java.util.stream.Stream.concat(
                branch.casualties().stream(), branch.survivors().stream()).anyMatch(unit -> unit.fighter()
                .equals(reference))));
    }

    private static GameState play(GameState game, UnitId... members) {
        var next = Orders.apply(game, Orders.to(TARGET, members));
        return next.world().snapshot().orders().orderOf(members[0]).isPresent()
                ? Orders.apply(next, Go.INSTANCE) : next;
    }

    private static BattlePositionResult attack(GameState game, PositionGraph graph,
                                                com.kniazkov.war.core.unit.UnitId id, Garrison garrison) {
        return report(game, new BattlePositionQuery(graph, Side.RED, new Cell(7, 11),
                Set.of(new FighterRef.Own(id)), DefenseFixtures.WEST, Optional.of(garrison)));
    }

    private static PositionGraph graph(GameState game, Side observer) {
        return PositionGraphPass.INSTANCE.analyze(new SessionPosition(game).forPlayer(observer));
    }

    private static BattlePositionResult report(GameState game, BattlePositionQuery query) {
        var before = game.snapshot();
        var request = new PassRequest<>(query.graph().key(), query);
        var result = request.run(BattlePositionPass.INSTANCE).valueFor(query.graph().key()).orElseThrow();
        assertEquals(result, request.run(BattlePositionPass.INSTANCE).valueFor(query.graph().key()).orElseThrow());
        assertEquals(before, game.snapshot());
        return result;
    }
}
