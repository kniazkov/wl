package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.economy.PayrollLoss;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.ProductionNotice;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.RoundMessages;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Видимость сообщений и ответы после загрузки на незакрытом окне. */
final class NoticeCommandTest {
    @Test
    void onlyHumanCanCloseProductionNotice() {
        var game = Orders.start(Orders.world());
        var release = new ReleaseRequest(Side.RED, Orders.HOME, Orders.TYPES.spearman());
        var notice = new ProductionNotice(ProductionNotice.Kind.FAILURE, release);
        var messages = new RoundMessages(List.of(notice), List.of());
        var waiting = message(game, TurnPhase.PRODUCTION_NOTICE, messages);
        var positions = new SessionPosition(waiting);
        var shown = positions.forPlayer(Side.RED).pendingDecision().orElseThrow();
        assertEquals(new MessageView.Production(notice), shown);
        assertTrue(positions.forPlayer(Side.BLUE).pendingDecision().isEmpty());
        Orders.reject(waiting, Side.BLUE, GameCommand.CLOSE_PRODUCTION_NOTICE, RejectionReason.WRONG_SIDE);
        var closed = Orders.apply(waiting, GameCommand.CLOSE_PRODUCTION_NOTICE);
        assertEquals(TurnPhase.PAYROLL, closed.turn().phase());
        Orders.reject(closed, Side.RED, GameCommand.CLOSE_PRODUCTION_NOTICE, RejectionReason.WRONG_PHASE);
    }

    @Test
    void closingLossSummaryResumesMovementReset() {
        var lost = Orders.world().troops().add(Orders.TYPES.orc(), Side.RED, Orders.FIELD);
        var game = Orders.start(lost.state().removeUnit(lost.id()));
        var loss = new PayrollLoss(lost.id(), Orders.TYPES.orc(), PayrollLoss.Cause.DESERTION);
        var messages = new RoundMessages(List.of(), List.of(loss));
        var waiting = message(game, TurnPhase.DESERTION_NOTICE, messages);
        var shown = new SessionPosition(waiting).forPlayer(Side.RED).pendingDecision().orElseThrow();
        assertEquals(new MessageView.Desertion(List.of(loss)), shown);
        var closed = Orders.apply(waiting, GameCommand.CLOSE_DESERTION_NOTICE);
        assertEquals(TurnPhase.MOVEMENT, closed.turn().phase());
        assertTrue(closed.snapshot().messages().losses().isEmpty());
    }

    @Test
    void multipleKnightsMayExchangeItemsWhileTheBagIsEmpty() {
        var first = Orders.world().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var second = first.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var donor = second.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var remote = donor.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.HOME);
        var setup = remote.state().withBonuses(donor.id(), List.of(Bonus.COMMAND_2));
        var game = Orders.start(setup);
        var waiting = game.pickups().afterEvent(Side.RED, game.world().removeUnit(donor.id()), List.of(Orders.FIELD));
        Orders.reject(waiting, Side.RED, BonusCommand.Answer.TAKE_ALL, RejectionReason.INVALID_SELECTION);
        var pick = BonusCommand.Direction.PICK_UP;
        var away = new BonusCommand.Transfer(remote.id(), pick, Set.of(0));
        Orders.reject(waiting, Side.RED, away, RejectionReason.INVALID_SELECTION);
        var empty = Orders.apply(waiting, new BonusCommand.Transfer(first.id(), pick, Set.of(0)));
        assertEquals(TurnPhase.PICKUP, empty.turn().phase());
        var drop = new BonusCommand.Transfer(first.id(), BonusCommand.Direction.DROP, Set.of(0));
        var donated = Orders.apply(empty, drop);
        var taken = Orders.apply(donated, new BonusCommand.Transfer(second.id(), pick, Set.of(0)));
        var closed = Orders.apply(taken, BonusCommand.Answer.CLOSE);
        assertEquals(List.of(Bonus.COMMAND_2), closed.world().unit(second.id()).orElseThrow().bonuses());
        assertTrue(closed.turn().canIssueOrders(Side.RED));
    }

    private static GameState message(GameState game, TurnPhase phase, RoundMessages messages) {
        var turn = TurnState.forSide(2, phase, Side.RED);
        var snapshot = new GameSnapshot(game.world().snapshot(), turn, Side.RED, messages,
                game.snapshot().random(), game.snapshot().recruitment());
        return GameState.restore(game.world().map(), snapshot);
    }
}
