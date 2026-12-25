package com.kniazkov.war.session;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.core.view.TurnView;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Стадия чужого закрытого решения не служит дополнительным источником скрытых сведений P01. */
final class TurnViewTest {
    @Test
    void hidesTheExistenceOfAnOpponentsRecruitmentOffer() {
        var session = UUID.randomUUID();
        var red = new PositionKey(session, 1, Side.RED);
        var blue = new PositionKey(session, 1, Side.BLUE);
        var check = TurnState.forSide(5, TurnPhase.RECRUITMENT, Side.RED);
        var offer = TurnState.forSide(5, TurnPhase.RECRUITMENT_DECISION, Side.RED);
        assertEquals(TurnView.of(check, blue), TurnView.of(offer, blue));
        assertTrue(TurnView.of(offer, blue).phase().isEmpty());
        assertNotEquals(TurnView.of(check, red), TurnView.of(offer, red));
        assertEquals(TurnPhase.RECRUITMENT_DECISION, TurnView.of(offer, red).phase().orElseThrow());
        var orders = TurnState.forSide(5, TurnPhase.ORDERS, Side.RED);
        assertEquals(TurnPhase.ORDERS, TurnView.of(orders, blue).phase().orElseThrow());
        assertTrue(TurnView.of(orders, red).canIssueOrders(Side.RED));
        assertFalse(TurnView.of(orders, blue).canIssueOrders(Side.BLUE));
    }
}
