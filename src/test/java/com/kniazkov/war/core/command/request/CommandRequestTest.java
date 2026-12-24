package com.kniazkov.war.core.command.request;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.PositionKey;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Проверки привязки действия к позиции игрока. */
final class CommandRequestTest {
    private static final UUID SESSION = new UUID(0, 1);
    private static final PositionKey POSITION = new PositionKey(SESSION, 7, Side.RED);
    private static final Command CANCEL = new CancelOrder(Set.of(new UnitId(3)));

    @Test
    void distinguishesRequestsForDifferentPositions() {
        var request = new CommandRequest(POSITION, CANCEL);
        assertSame(POSITION, request.position());
        assertSame(CANCEL, request.command());
        assertNotEquals(request, new CommandRequest(new PositionKey(SESSION, 7, Side.BLUE), CANCEL));
        assertNotEquals(request, new CommandRequest(new PositionKey(SESSION, 8, Side.RED), CANCEL));
        assertNotEquals(request, new CommandRequest(new PositionKey(new UUID(0, 2), 7, Side.RED), CANCEL));
    }

    @Test
    void rejectsIncompleteRequests() {
        assertThrows(NullPointerException.class, () -> new CommandRequest(null, CANCEL));
        assertThrows(NullPointerException.class, () -> new CommandRequest(POSITION, null));
    }
}
