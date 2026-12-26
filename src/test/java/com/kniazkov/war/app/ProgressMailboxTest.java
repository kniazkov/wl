package com.kniazkov.war.app;

import com.kniazkov.war.ui.menu.ProgressStatus;
import java.awt.EventQueue;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ProgressMailboxTest {
    @Test
    void thousandEventsWhileEdtBusyCoalesceToOneLatestEvent() throws Exception {
        var received = new ArrayList<ProgressStatus>();
        var mail = new ProgressMailbox(received::add);
        EventQueue.invokeAndWait(() -> {
            for (int i = 0; i <= 1000; i++) {
                mail.offer(ProgressStatus.counted("progress.assessment", i, 1000));
            }
            assertTrue(received.isEmpty());
        });
        EventQueue.invokeAndWait(() -> {
            assertEquals(1, received.size());
            assertEquals(ProgressStatus.counted("progress.assessment", 1000, 1000), received.getFirst());
            mail.discard();
        });
    }

    @Test
    void queuedAndLateEventsFromClosedOperationNeverReachTheNextPage() throws Exception {
        var received = new ArrayList<ProgressStatus>();
        var old = new ProgressMailbox(received::add);
        var next = new ProgressMailbox(received::add);
        var event = ProgressStatus.unknown("progress.read");
        EventQueue.invokeAndWait(() -> {
            old.offer(ProgressStatus.unknown("progress.save"));
            old.discard();
            next.offer(event);
            old.offer(ProgressStatus.unknown("progress.map"));
        });
        EventQueue.invokeAndWait(() -> {
            assertEquals(1, received.size());
            assertEquals(event, received.getFirst());
            next.discard();
        });
    }
}
