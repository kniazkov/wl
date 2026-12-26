package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.core.view.PendingDecision;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.RecruitmentView;
import com.kniazkov.war.core.view.TurnView;
import com.kniazkov.war.engine.recruitment.RecruitmentState;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.RoundMessages;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Видимость обязательных решений в представлениях всех цветов одной версии. */
final class PendingDecisionTest {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell PRIZE = new Cell(15, 15);
    private static final UnitCatalog UNITS = GameRules.current().units();

    @Test
    void cannotOfferRegularOrdersWhileWaitingForADecision() {
        var red = new SessionPosition(capture(Side.RED)).forPlayer(Side.RED);
        assertTrue(red.pendingDecision().isPresent());
        assertThrows(IllegalArgumentException.class, () -> new PlayerPosition(red.key(), red.inspection(),
                TurnView.of(TurnState.forSide(red.round(), TurnPhase.ORDERS, Side.RED), red.key()),
                red.pendingDecision(),
                red.sieges(), red.marches(), red.observations(), red.strengthHistory()));
    }

    @Test
    void pickupPrecedesCastleManagementEvenAfterReload() {
        var first = new SessionPosition(capture(Side.RED));
        var pickup = assertInstanceOf(PickupView.class, onlyRed(first));
        assertEquals(PRIZE, pickup.cell());
        assertEquals(List.of(Bonus.COMMAND_2), pickup.bonuses());
        var restored = new SessionPosition(reload(first.game()));
        assertEquals(pickup, onlyRed(restored));

        var next = restored.next(restored.game().pickups().takeAll(Side.RED, PRIZE));
        var castle = assertInstanceOf(CastleProductionView.class, onlyRed(next));
        assertEquals(PRIZE, castle.castle());
        assertTrue(castle.order().isEmpty());
        assertEquals(next.game().world().economy().of(Side.RED).gold(), castle.gold());
        assertEquals(castle, onlyRed(new SessionPosition(reload(next.game()))));
        assertSame(pickup, onlyRed(first));

        var ordered = next.next(next.game().castleProduction().order(Side.RED, PRIZE, UNITS.archer()));
        var updated = assertInstanceOf(CastleProductionView.class, onlyRed(ordered));
        assertSame(UNITS.archer(), updated.order().orElseThrow().type());
        assertTrue(castle.order().isEmpty());
        var closed = ordered.next(ordered.game().castleProduction().close(Side.RED, PRIZE));
        assertNoDecision(closed);
        assertTrue(closed.forPlayer(Side.RED).canIssueOrders());
        assertTrue(closed.game().castleProduction(PRIZE).view(Side.RED).isPresent());
    }

    @Test
    void computerGetsPickupButNoMandatoryCastleWindow() {
        var position = new SessionPosition(capture(Side.BLUE));
        assertInstanceOf(PickupView.class, onlyRed(position));
        var closed = position.next(position.game().pickups().close(Side.RED, PRIZE));
        assertNoDecision(closed);
        assertTrue(closed.forPlayer(Side.RED).canIssueOrders());
    }

    @Test
    void emptyBagStaysOpenForTwoKnightsUntilTheyFinishExchangingItems() {
        var game = SessionScenario.orders(Side.RED);
        var first = game.world().troops().add(UNITS.knight(), Side.RED, HOME);
        var second = first.state().troops().add(UNITS.knight(), Side.RED, HOME);
        var world = second.state().withBonuses(first.id(), List.of(Bonus.COMMAND_2))
                .bags().drop(Side.RED, first.id(), Set.of(0));
        var open = new SessionPosition(game.pickups().afterEvent(Side.RED, world, List.of(HOME)));
        var initial = assertInstanceOf(PickupView.class, onlyRed(open));
        assertEquals(second.id(), initial.knights().getFirst().id());
        var taken = open.next(open.game().pickups().pickUp(Side.RED, second.id(), Set.of(0)));
        var empty = assertInstanceOf(PickupView.class, onlyRed(taken));
        assertTrue(empty.bonuses().isEmpty());
        assertEquals(2, empty.knights().size());
        assertEquals(second.id(), empty.knights().getLast().id());
        assertEquals(List.of(Bonus.COMMAND_2), empty.knights().getLast().bonuses());
        assertEquals(empty, onlyRed(new SessionPosition(reload(taken.game()))));
        var dropped = taken.next(taken.game().pickups().drop(Side.RED, second.id(), Set.of(0)));
        var updated = assertInstanceOf(PickupView.class, onlyRed(dropped));
        assertEquals(List.of(Bonus.COMMAND_2), updated.bonuses());
        assertEquals(second.id(), updated.knights().getLast().id());
        assertTrue(updated.knights().getLast().bonuses().isEmpty());
        assertEquals(second.id(), initial.knights().getFirst().id());
        assertTrue(empty.bonuses().isEmpty());
        assertNoDecision(dropped.next(dropped.game().pickups().close(Side.RED, HOME)));
    }

    @Test
    void offerHidesCompanionsAndOnlyThePayingHumanSeesArrivals() {
        var checking = new SessionPosition(recruitment(Side.RED));
        assertNoDecision(checking);
        var open = checking.next(checking.game().recruitment().check(Side.RED));
        var offer = new RecruitmentView.Offer(HOME, 750);
        assertEquals(offer, onlyRed(open));
        assertEquals(offer, onlyRed(new SessionPosition(reload(open.game()))));
        long gold = open.game().world().economy().of(Side.RED).gold();
        var paid = open.next(open.game().recruitment().accept(Side.RED));
        var arrivals = new RecruitmentView.Arrivals(HOME, List.of(UNITS.dragon(), UNITS.knight()));
        assertEquals(arrivals, onlyRed(paid));
        assertEquals(offer, onlyRed(open));
        var restored = reload(paid.game());
        assertEquals(arrivals, onlyRed(new SessionPosition(restored)));
        var closed = new SessionPosition(restored.recruitment().closeArrivals());
        assertNoDecision(closed);
        assertEquals(gold - offer.price(), closed.game().world().economy().of(Side.RED).gold());
    }

    @Test
    void computerGetsTheSameOfferAndContinuesWithoutAnArrivalMessage() {
        var open = new SessionPosition(recruitment(Side.BLUE).recruitment().check(Side.RED));
        assertEquals(new RecruitmentView.Offer(HOME, 750), onlyRed(open));
        var paid = open.next(open.game().recruitment().accept(Side.RED));
        assertNoDecision(paid);
        assertEquals(TurnState.forSide(5, TurnPhase.RECRUITMENT, Side.BLUE), paid.game().turn());
    }

    @Test
    void decliningTheOfferRemovesItWithoutChargingThePlayer() {
        var open = new SessionPosition(recruitment(Side.RED).recruitment().check(Side.RED));
        assertInstanceOf(RecruitmentView.Offer.class, onlyRed(open));
        var declined = open.next(open.game().recruitment().decline(Side.RED));
        assertSame(open.game().world(), declined.game().world());
        assertNoDecision(declined);
    }

    @Test
    void answersUseOnlyTheSavedOfferAndOnlyOnce() {
        var offer = recruitment(Side.RED).recruitment().check(Side.RED);
        var gold = offer.world().economy().of(Side.RED).gold();
        Orders.reject(offer, Side.BLUE, RecruitmentCommand.ACCEPT, RejectionReason.WRONG_SIDE);
        var hired = Orders.apply(offer, RecruitmentCommand.ACCEPT);
        Orders.reject(hired, Side.RED, RecruitmentCommand.ACCEPT, RejectionReason.WRONG_PHASE);
        var closed = Orders.apply(hired, RecruitmentCommand.CLOSE_ARRIVALS);
        assertEquals(gold - 750, closed.world().economy().of(Side.RED).gold());
        var declined = Orders.apply(offer, RecruitmentCommand.DECLINE);
        assertEquals(gold, declined.world().economy().of(Side.RED).gold());
        var computer = recruitment(Side.BLUE).recruitment().check(Side.RED);
        var accepted = Orders.apply(computer, RecruitmentCommand.ACCEPT);
        assertEquals(TurnPhase.RECRUITMENT, accepted.turn().phase());
    }

    @Test
    void captureRequiresPickupThenManagementOfExactlyThatCastle() {
        var pickup = capture(Side.RED);
        Orders.reject(pickup, Side.RED, CastleCommand.Close.INSTANCE, RejectionReason.WRONG_PHASE);
        var castle = Orders.apply(pickup, BonusCommand.Answer.TAKE_ALL);
        assertTrue(castle.world().bags().at(PRIZE).isEmpty());
        Orders.reject(castle, Side.RED, new CastleCommand.Upgrade(HOME), RejectionReason.INVALID_TARGET);
        var produce = new CastleCommand.Production(new Cell(16, 16), Optional.of(UNITS.archer()), false);
        var ordered = Orders.apply(castle, produce);
        var closed = Orders.apply(ordered, CastleCommand.Close.INSTANCE);
        assertEquals(UNITS.archer(), closed.world().castles().at(PRIZE).order().orElseThrow().type());
        assertTrue(closed.turn().canIssueOrders(Side.RED));
        var left = Orders.apply(pickup, BonusCommand.Answer.CLOSE);
        assertTrue(left.world().bags().at(PRIZE).isPresent());
    }

    private static PendingDecision onlyRed(SessionPosition position) {
        for (var side : Side.values()) {
            var view = position.forPlayer(side);
            assertFalse(view.canIssueOrders(), side.name());
            assertEquals(side == Side.RED, view.pendingDecision().isPresent(), side.name());
        }
        return position.forPlayer(Side.RED).pendingDecision().orElseThrow();
    }

    private static void assertNoDecision(SessionPosition position) {
        for (var side : Side.values()) {
            assertTrue(position.forPlayer(side).pendingDecision().isEmpty(), side.name());
        }
    }

    private static GameState reload(GameState game) {
        return GameState.restore(game.world().map(), game.snapshot());
    }

    private static GameState capture(Side human) {
        var enemy = new Cell(30, 30);
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, PRIZE))
                .place(new MapObject(MapObject.Type.CASTLE, enemy))
                .build();
        var spec = new CastleSpec(35, List.of(UNITS.spearman()));
        var prize = new CastleSpec(38, List.of(UNITS.archer()), Optional.of(Bonus.COMMAND_2));
        var world = new WorldState(map, Map.of(HOME, CastleState.starting(spec, Side.RED),
                enemy, CastleState.starting(spec, Side.BLUE), PRIZE, CastleState.neutral(prize, 2)));
        var knight = world.troops().add(UNITS.knight(), Side.RED, new Cell(14, 15));
        var game = GameState.start(knight.state(), human, 17).settle(Side.RED).settle(Side.BLUE)
                .refreshMovement().finishAssessment(human == Side.RED ? Side.BLUE : Side.RED);
        var captured = game.world().withCastleOwner(PRIZE, Side.RED)
                .troops().occupy(Side.RED, PRIZE, Set.of(knight.id()));
        return game.pickups().afterEvent(Side.RED, captured, List.of(PRIZE));
    }

    private static GameState recruitment(Side human) {
        var game = SessionScenario.orders(human);
        var world = game.world().economy().credit(Side.RED, 1000);
        var offer = new KnightOffer(750, List.of(UNITS.dragon()));
        var due = new RecruitmentState(OptionalInt.empty(), 5, Optional.of(offer));
        var dates = Map.of(Side.RED, due, Side.BLUE, game.snapshot().recruitment().get(Side.BLUE));
        var turn = TurnState.forSide(5, TurnPhase.RECRUITMENT, Side.RED);
        var snapshot = new GameSnapshot(world.snapshot(), turn, human, RoundMessages.EMPTY,
                game.snapshot().random(), dates);
        return GameState.restore(world.map(), snapshot);
    }
}
