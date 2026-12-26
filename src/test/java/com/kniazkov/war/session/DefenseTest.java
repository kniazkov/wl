package com.kniazkov.war.session;

import com.kniazkov.war.ai.defense.DefensePass;
import com.kniazkov.war.ai.defense.DefenseQuery;
import com.kniazkov.war.ai.defense.Reinforcement.Status;
import com.kniazkov.war.ai.defense.Reserve;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.DefenseFixtures.BRIDGE;
import static com.kniazkov.war.session.DefenseFixtures.EAST;
import static com.kniazkov.war.session.DefenseFixtures.RESERVE;
import static com.kniazkov.war.session.DefenseFixtures.WEST;
import static com.kniazkov.war.session.DefenseFixtures.at;
import static com.kniazkov.war.session.DefenseFixtures.corridor;
import static com.kniazkov.war.session.DefenseFixtures.deadline;
import static com.kniazkov.war.session.DefenseFixtures.end;
import static com.kniazkov.war.session.DefenseFixtures.ids;
import static com.kniazkov.war.session.DefenseFixtures.option;
import static com.kniazkov.war.session.DefenseFixtures.query;
import static com.kniazkov.war.session.DefenseFixtures.report;
import static com.kniazkov.war.session.DefenseFixtures.reserve;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P09.1, общий резерв, мост, вместимость и границы наблюдения. */
final class DefenseTest {
    @Test
    void p091BlueArrivesInRoundEightAfterRedButBeforeBlack() {
        var guard = corridor().troops().add(TYPES.spearman(), Side.BLUE, WEST);
        var foot = guard.state().troops().add(TYPES.spearman(), Side.BLUE, RESERVE);
        var game = at(foot.state(), 7, Side.RED);
        game = at(game, game.world().withRemainingMovement(foot.id(), 0), 7, Side.RED);
        var red = deadline(WEST, 8, Side.RED);
        var black = deadline(WEST, 8, Side.BLACK);
        var group = reserve(RESERVE, foot.id());
        var query = query(game, Side.BLUE, List.of(red, black), group);
        var report = report(game, query);
        var late = option(report, group, red);
        var ready = option(report, group, black);
        assertEquals(new TurnMoment(8, Side.BLUE), late.arrival().orElseThrow());
        assertEquals(late.arrival(), ready.arrival());
        assertEquals(Status.LATE, late.status());
        assertEquals(Status.READY, ready.status());
        assertTrue(DefensePass.INSTANCE.variant(query, List.of(late)).isEmpty());
        var variant = DefensePass.INSTANCE.variant(query, List.of(ready)).orElseThrow();
        assertEquals(Set.of(guard.id()), ids(variant, red));
        assertEquals(Set.of(guard.id(), foot.id()), ids(variant, black));
        var eighth = end(end(end(game, Side.RED), Side.BLUE), Side.BLACK);
        assertEquals(8, eighth.turn().round());
        assertEquals(ids(variant, red), ids(eighth, WEST));
        var blue = end(eighth, Side.RED);
        var moved = Orders.apply(blue, Side.BLUE, Orders.to(WEST, foot.id()));
        var beforeBlack = end(moved, Side.BLUE);
        assertEquals(ids(variant, black), ids(beforeBlack, WEST));
    }

    @Test
    void sharedReserveCannotBeDuplicatedAndTwoIndependentGroupsCanFillDifferentCastles() {
        var fixture = crowded();
        var west = deadline(WEST, 1, Side.BLACK);
        var east = deadline(EAST, 1, Side.BLACK);
        var a = reserve(RESERVE, fixture.first());
        var b = reserve(RESERVE, fixture.second());
        var both = reserve(RESERVE, fixture.first(), fixture.second());
        var query = query(fixture.game(), Side.BLUE, List.of(west, east), a, b, both);
        var report = report(fixture.game(), query);
        assertEquals(Status.NO_SPACE, option(report, both, west).status());
        assertEquals(Status.READY, option(report, both, east).status());
        assertTrue(DefensePass.INSTANCE.variant(query,
                List.of(option(report, a, west), option(report, a, east))).isEmpty());
        assertTrue(DefensePass.INSTANCE.variant(query,
                List.of(option(report, a, west), option(report, b, west))).isEmpty());
        var variant = DefensePass.INSTANCE.variant(query,
                List.of(option(report, a, west), option(report, b, east))).orElseThrow();
        var moved = Orders.apply(fixture.game(), Side.BLUE, Orders.to(WEST, fixture.first()));
        var complete = Orders.apply(moved, Side.BLUE, Orders.to(EAST, fixture.second()));
        assertEquals(32, ids(variant, west).size());
        assertEquals(ids(variant, west), ids(complete, WEST));
        assertEquals(ids(variant, east), ids(complete, EAST));
        assertThrows(UnsupportedOperationException.class, () -> report.options().clear());
        assertThrows(UnsupportedOperationException.class, () -> variant.garrisons().clear());
    }

    @Test
    void blockedBridgeCutsOffOneCastleWithoutChangingTheOther() {
        var foot = corridor().troops().add(TYPES.spearman(), Side.BLUE, RESERVE);
        var game = at(foot.state(), 1, Side.BLUE);
        var west = deadline(WEST, 1, Side.BLACK);
        var east = deadline(EAST, 1, Side.BLACK);
        var group = reserve(RESERVE, foot.id());
        var open = query(game, Side.BLUE, List.of(west, east), group);
        var original = report(game, open);
        var block = foot.state().troops().add(TYPES.spearman(), Side.RED, BRIDGE);
        var closed = at(block.state(), 1, Side.BLUE);
        var blocked = report(closed, query(closed, Side.BLUE, List.of(west, east), group));
        assertEquals(Status.READY, option(original, group, east).status());
        assertEquals(Status.UNREACHABLE, option(blocked, group, east).status());
        assertEquals(option(original, group, west), option(blocked, group, west));
        Orders.reject(closed, Side.BLUE, Orders.to(EAST, foot.id()), RejectionReason.NO_ROUTE);
    }

    @Test
    void foreignMovementRemainsUnknownAndPassedOwnTurnWaitsForTheNextRound() {
        var foot = corridor().troops().add(TYPES.spearman(), Side.BLUE, RESERVE);
        var game = at(foot.state(), 1, Side.BLUE);
        var black = deadline(WEST, 1, Side.BLACK);
        var visible = new Reserve(RESERVE, Set.of(new FighterRef.Visible(RESERVE, 0, TYPES.spearman())));
        var first = report(game, query(game, Side.RED, List.of(black), visible));
        var tired = at(game, game.world().withRemainingMovement(foot.id(), 0), 1, Side.BLUE);
        assertEquals(first, report(tired, query(tired, Side.RED, List.of(black), visible)));
        assertEquals(Status.READY, option(first, visible, black).status());
        var after = at(game, game.world(), 1, Side.BLACK);
        var own = reserve(RESERVE, foot.id());
        var passed = report(after, query(after, Side.BLUE, List.of(black), own));
        assertEquals(Status.LATE, option(passed, own, black).status());
        assertEquals(new TurnMoment(2, Side.BLUE), option(passed, own, black).arrival().orElseThrow());
        var generated = DefenseQuery.from(query(game, Side.RED, List.of(black), visible).graph(),
                Side.BLUE, List.of(black));
        assertTrue(generated.reserves().contains(visible));
    }

    private static Fixture crowded() {
        WorldState world = corridor();
        for (int i = 0; i < 31; i++) {
            world = world.troops().add(TYPES.spearman(), Side.BLUE, WEST).state();
        }
        var guard = world.troops().add(TYPES.spearman(), Side.BLUE, EAST);
        var first = guard.state().troops().add(TYPES.spearman(), Side.BLUE, RESERVE);
        var second = first.state().troops().add(TYPES.spearman(), Side.BLUE, RESERVE);
        return new Fixture(at(second.state(), 1, Side.BLUE), first.id(), second.id());
    }

    private record Fixture(com.kniazkov.war.engine.turn.GameState game,
                           com.kniazkov.war.core.unit.UnitId first, com.kniazkov.war.core.unit.UnitId second) {
    }
}
