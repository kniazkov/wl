package com.kniazkov.war.core.view;

import com.kniazkov.war.core.side.Side;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Проверки границ версии позиции и обязательных частей ключа.
 */
final class PositionKeyTest {
    private static final UUID SESSION = new UUID(0, 1);

    @Test
    void acceptsInitialRevision() {
        assertEquals(0, new PositionKey(SESSION, 0, Side.RED).revision());
    }

    @Test
    void rejectsNegativeRevision() {
        assertThrows(IllegalArgumentException.class, () -> new PositionKey(SESSION, -1, Side.RED));
    }

    @Test
    void requiresSessionAndObserver() {
        assertThrows(NullPointerException.class, () -> new PositionKey(null, 0, Side.RED));
        assertThrows(NullPointerException.class, () -> new PositionKey(SESSION, 0, null));
    }
}
