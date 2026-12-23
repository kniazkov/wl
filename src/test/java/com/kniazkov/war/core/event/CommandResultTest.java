package com.kniazkov.war.core.event;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверки признака изменения позиции и обязательной причины отказа. */
final class CommandResultTest {
    @Test
    void onlyAppliedChangesPosition() {
        assertTrue(CommandResult.Applied.INSTANCE.changed());
        assertFalse(CommandResult.Unchanged.INSTANCE.changed());
        for (var reason : RejectionReason.values()) {
            var rejection = new CommandResult.Rejected(reason);
            assertFalse(rejection.changed());
            assertEquals(reason, rejection.reason());
        }
    }

    @Test
    void requiresRejectionReason() {
        assertThrows(NullPointerException.class, () -> new CommandResult.Rejected(null));
    }
}
