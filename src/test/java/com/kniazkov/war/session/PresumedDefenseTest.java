package com.kniazkov.war.session;

import com.kniazkov.war.ai.defense.AttackDeadline;
import com.kniazkov.war.ai.defense.Defender;
import com.kniazkov.war.ai.ferry.ArrivalPass;
import com.kniazkov.war.ai.ferry.ArrivalQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.ai.defense.PresumedDefensePass;
import com.kniazkov.war.ai.defense.PresumedDefenseQuery;
import com.kniazkov.war.ai.defense.PresumedDefenseReport;
import com.kniazkov.war.ai.defense.PresumedDefenseSelection;
import com.kniazkov.war.ai.defense.Reinforcement;
import com.kniazkov.war.ai.defense.Reserve;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.DefenseFixtures.EAST;
import static com.kniazkov.war.session.DefenseFixtures.RESERVE;
import static com.kniazkov.war.session.DefenseFixtures.WEST;
import static com.kniazkov.war.session.DefenseFixtures.at;
import static com.kniazkov.war.session.DefenseFixtures.corridor;
import static com.kniazkov.war.session.DefenseFixtures.deadline;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Общие P09 сроки и совместимость на условной расстановке, с проверкой настоящих команд. */
final class PresumedDefenseTest {
    @Test
    void sameRoundDefenseAndNextRoundAfterSpentPointsUseColorOrder() {
        var foot = corridor().troops().add(TYPES.spearman(), Side.BLUE, RESERVE);
        var game = at(foot.state(), 7, Side.BLUE);
        var position = model(game, Side.RED, Side.BLUE);
        var group = group(position, RESERVE);
        var fighter = position.roster().fighter(group.members().iterator().next()).orElseThrow().model();
        var tired = position.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(fighter.withRemainingMovement(0), RESERVE))));
        var red = deadline(WEST, 8, Side.RED);
        var black = deadline(WEST, 8, Side.BLACK);
        var input = query(tired, List.of(black, red), group);
        var report = PresumedDefensePass.INSTANCE.analyze(input);
        var late = option(report, group, red);
        var ready = option(report, group, black);
        assertEquals(new TurnMoment(8, Side.BLUE), ready.arrival().orElseThrow());
        assertEquals(Reinforcement.Status.LATE, late.status());
        assertEquals(Reinforcement.Status.READY, ready.status());
        assertEquals(PresumedDefenseSelection.Status.IMPOSSIBLE, select(input, report, late).status());
        var variant = select(input, report, ready).variant().orElseThrow();
        assertEquals(0, variant.garrisons().getFirst().defenders().size());
        assertEquals(group.members(), references(variant.garrisons().getLast().defenders()));
        var moved = Orders.apply(game, Side.BLUE, Orders.to(WEST, foot.id()));
        assertEquals(WEST, moved.world().troops().location(foot.id()).orElseThrow());
        var changed = query(position, List.of(red, black), group);
        assertEquals(PresumedDefenseSelection.Status.STALE, select(changed, report, ready).status());
        assertEquals(new TurnMoment(7, Side.BLUE), option(PresumedDefensePass.INSTANCE.analyze(changed),
                group, red).arrival().orElseThrow());
    }

    @Test
    void crowdedGarrisonAndIndependentReservesAreCheckedTogether() {
        var scenario = crowded();
        var position = model(scenario.game(), Side.BLUE, Side.RED);
        var first = new Reserve(RESERVE, Set.of(new FighterRef.Own(scenario.first())));
        var second = new Reserve(RESERVE, Set.of(new FighterRef.Own(scenario.second())));
        var both = group(position, RESERVE);
        var west = deadline(WEST, 1, Side.BLACK);
        var east = deadline(EAST, 1, Side.BLACK);
        var input = query(position, List.of(east, west), both, second, first);
        var report = PresumedDefensePass.INSTANCE.analyze(input);
        assertEquals(Reinforcement.Status.NO_SPACE, option(report, both, west).status());
        var a = option(report, first, west);
        var b = option(report, second, east);
        assertEquals(PresumedDefenseSelection.Status.IMPOSSIBLE, select(input, report, a,
                option(report, first, east)).status());
        assertEquals(PresumedDefenseSelection.Status.IMPOSSIBLE, select(input, report, a,
                option(report, second, west)).status());
        var variant = select(input, report, a, b).variant().orElseThrow();
        var moved = Orders.apply(scenario.game(), Side.BLUE, Orders.to(WEST, scenario.first()));
        moved = Orders.apply(moved, Side.BLUE, Orders.to(EAST, scenario.second()));
        assertEquals(32, variant.garrisons().getFirst().defenders().size());
        assertEquals(DefenseFixtures.ids(variant, west), DefenseFixtures.ids(moved, WEST));
        assertEquals(DefenseFixtures.ids(variant, east), DefenseFixtures.ids(moved, EAST));
        assertEquals(report, PresumedDefensePass.INSTANCE.analyze(query(position, List.of(west, east),
                first, second, both)));
    }

    @Test
    void shipCarriersAreSharedResourcesAndActualLandingExcludesShip() {
        var map = DefenseFixtures.map();
        var berth = new Cell(8, 10);
        for (int x = berth.x(); x < EAST.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var shore = new Cell(7, 10);
        map.terrain(shore, Terrain.PLAIN);
        var ship = DefenseFixtures.world(map).troops().add(TYPES.ship(), Side.BLUE, berth);
        var first = ship.state().troops().add(TYPES.spearman(), Side.BLUE, shore);
        var second = first.state().troops().add(TYPES.spearman(), Side.BLUE, shore);
        var game = at(second.state(), 1, Side.BLUE);
        var position = model(game, Side.BLUE, Side.RED);
        var a = new Reserve(shore, Set.of(new FighterRef.Own(first.id())));
        var b = new Reserve(shore, Set.of(new FighterRef.Own(second.id())));
        var both = new Reserve(shore, Set.of(new FighterRef.Own(first.id()), new FighterRef.Own(second.id())));
        var attack = deadline(EAST, 1, Side.BLACK);
        var query = query(position, List.of(attack), a, b, both);
        var report = PresumedDefensePass.INSTANCE.analyze(query);
        var choice = option(report, both, attack);
        assertEquals(Reinforcement.Status.READY, choice.status());
        var forecast = select(query, report, choice).variant().orElseThrow();
        assertEquals(both.members(), references(forecast.garrisons().getFirst().defenders()));
        assertEquals(PresumedDefenseSelection.Status.IMPOSSIBLE, select(query, report, option(report, a, attack),
                option(report, b, attack)).status());
        var view = DefenseFixtures.query(game, Side.BLUE, List.of(attack)).graph().facts();
        var actual = new ArrivalQuery(view, shore, Set.of(first.id(), second.id()), EAST, Moment.CURRENT, Set.of());
        var schedule = ArrivalPass.INSTANCE.analyze(actual).get(choice.route());
        assertTrue(schedule.carriers().contains(ship.id()));
        var moved = game;
        for (var step : schedule.steps()) {
            moved = Orders.apply(moved, Side.BLUE, step.command());
        }
        assertEquals(DefenseFixtures.ids(forecast, attack), DefenseFixtures.ids(moved, EAST));
        assertTrue(moved.world().troops().location(ship.id()).filter(cell -> !cell.equals(EAST)).isPresent());
    }

    @Test
    void blockedRouteAndBudgetStayUnknownAndOmittedAndPrivateFactsAreInvariant() {
        var hero = corridor().troops().add(TYPES.knight(), Side.BLUE, RESERVE);
        var blocker = hero.state().troops().add(TYPES.spearman(), Side.RED, DefenseFixtures.BRIDGE);
        var game = at(blocker.state(), 1, Side.BLUE);
        var position = model(game, Side.RED, Side.BLUE);
        var first = group(position, RESERVE);
        var attack = deadline(EAST, 1, Side.BLACK);
        var query = query(position, List.of(attack), first);
        var report = PresumedDefensePass.INSTANCE.analyze(query);
        var unknown = option(report, first, attack);
        assertEquals(Reinforcement.Status.UNKNOWN, unknown.status());
        assertEquals(PresumedDefenseSelection.Status.UNKNOWN, select(query, report, unknown).status());
        var limited = new PresumedDefenseQuery(position, Side.BLUE, List.of(attack), List.of(first), 0);
        var omitted = PresumedDefensePass.INSTANCE.analyze(limited);
        assertEquals(PresumedDefenseSelection.Status.OMITTED,
                select(limited, omitted, option(omitted, first, attack)).status());
        var hidden = game.world().withBonuses(hero.id(), List.of(Bonus.FLIGHT))
                .withRemainingMovement(hero.id(), 0);
        var changed = at(game, hidden, 1, Side.BLUE);
        var before = changed.snapshot();
        var second = model(changed, Side.RED, Side.BLUE);
        assertEquals(position, second);
        assertEquals(report, PresumedDefensePass.INSTANCE.analyze(query(second, List.of(attack), first)));
        assertEquals(before, changed.snapshot());
    }

    private static Set<FighterRef> references(List<Defender> defenders) {
        return defenders.stream().map(item -> item.fighter()).collect(Collectors.toSet());
    }

    private static PresumedDefenseSelection select(PresumedDefenseQuery query, PresumedDefenseReport report,
                                                   Reinforcement... choices) {
        return PresumedDefensePass.INSTANCE.variant(query, report, List.of(choices));
    }

    private static PresumedDefenseQuery query(PresumedPosition position, List<AttackDeadline> attacks,
                                               Reserve... reserves) {
        return new PresumedDefenseQuery(position, Side.BLUE, attacks, List.of(reserves), 32);
    }

    private static Reinforcement option(PresumedDefenseReport report, Reserve reserve, AttackDeadline attack) {
        return DefenseFixtures.option(report.report(), reserve, attack);
    }

    private static Reserve group(PresumedPosition model, Cell cell) {
        return new Reserve(cell, StrikeSeriesTest.refs(model, cell));
    }

    private static PresumedPosition model(GameState game, Side observer, Side actor) {
        return PresumedPosition.from(new PositionGraph(new SessionPosition(game).forPlayer(observer)), actor);
    }

    private static Scenario crowded() {
        WorldState world = corridor();
        for (int i = 0; i < 31; i++) {
            world = world.troops().add(TYPES.spearman(), Side.BLUE, WEST).state();
        }
        var a = world.troops().add(TYPES.spearman(), Side.BLUE, RESERVE);
        var b = a.state().troops().add(TYPES.spearman(), Side.BLUE, RESERVE);
        return new Scenario(at(b.state(), 1, Side.BLUE), a.id(), b.id());
    }

    private record Scenario(GameState game, UnitId first,
                            UnitId second) {
    }
}
