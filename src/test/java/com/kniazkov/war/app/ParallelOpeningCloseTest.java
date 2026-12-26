package com.kniazkov.war.app;

import com.kniazkov.war.ai.ferry.BlockingAlternativeAssessment;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.DirectoryBusyException;
import java.awt.EventQueue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Закрытие настоящего Desktop не освобождает профиль до окончания всех прерванных альтернатив. */
@Timeout(30)
final class ParallelOpeningCloseTest {
    @TempDir
    private Path root;

    @Test
    void closeWaitsForWorkersBeforeProfileReleaseAndKeepsExactFiles() throws Exception {
        var assessment = new BlockingAlternativeAssessment();
        try (var profile = GameProfile.open(root, assessment)) {
            long number = profile.games().create(OpeningProgressTest.assessment());
            var display = new ProgressTestDisplay();
            var desktop = new Desktop(display, profile);
            var map = Files.readAllBytes(root.resolve("games/1.map"));
            var saved = Files.readAllBytes(root.resolve("games/1.wl"));
            try {
                EventQueue.invokeAndWait(() -> desktop.open(number));
                assertTrue(assessment.entered());
                EventQueue.invokeAndWait(desktop::close);
                assertTrue(assessment.stopping());
                assertEquals(2, assessment.active());
                assertFalse(display.disposed.isDone());
                assertThrows(DirectoryBusyException.class, () -> GameProfile.open(root));
                assessment.release();
                display.disposed.get(10, TimeUnit.SECONDS);
                assertEquals(0, assessment.active());
                assertArrayEquals(map, Files.readAllBytes(root.resolve("games/1.map")));
                assertArrayEquals(saved, Files.readAllBytes(root.resolve("games/1.wl")));
                try (var reopened = GameProfile.open(root); var queue = reopened.games().open(number,
                        SaveFailure::exit)) {
                    assertEquals(TurnPhase.ASSESSMENT, queue.current().game().turn().phase());
                }
            } finally {
                assessment.release();
                EventQueue.invokeAndWait(desktop::close);
                display.disposed.get(10, TimeUnit.SECONDS);
            }
        }
    }
}
