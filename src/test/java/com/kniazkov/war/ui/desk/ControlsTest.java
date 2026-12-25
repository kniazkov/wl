package com.kniazkov.war.ui.desk;

import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.ui.menu.DeletePage;
import com.kniazkov.war.ui.menu.SavesPage;
import com.kniazkov.war.ui.menu.SetupPage;
import java.awt.EventQueue;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ControlsTest {
    @Test
    void startNeedsTwoSidesAndSlidingWaterResetsGeography() throws Exception {
        var starts = new ArrayList<NewGame>();
        EventQueue.invokeAndWait(() -> {
            var panel = panel(new SetupPage(() -> { }, starts::add));
            click(panel, 1080, 613);
            click(panel, 990, 190);
            click(panel, 1080, 613);
            assertTrue(starts.isEmpty());
            click(panel, 1102, 430);
            click(panel, 593, 274);
            click(panel, 303, 393);
            click(panel, 1080, 613);
        });
        assertEquals(1, starts.size());
        var result = starts.getFirst();
        assertEquals(List.of(Side.RED, Side.BLUE), result.sides());
        assertEquals(Optional.of(Side.RED), result.human());
        assertEquals(0, result.map().shares().water());
        assertEquals(Geography.RANDOM, result.map().geography());
    }

    @Test
    void twoComputersCanStartWithoutAPlayerFromTheSetupScreen() throws Exception {
        var starts = new ArrayList<NewGame>();
        EventQueue.invokeAndWait(() -> {
            var panel = panel(new SetupPage(() -> { }, starts::add));
            click(panel, 1102, 190);
            click(panel, 1080, 613);
            assertTrue(starts.isEmpty());
            click(panel, 1102, 430);
            click(panel, 1080, 613);
        });
        assertEquals(1, starts.size());
        assertTrue(starts.getFirst().human().isEmpty());
        assertEquals(List.of(Side.RED, Side.BLUE), starts.getFirst().sides());
    }

    @Test
    void damagedEntryDoesNotHideAnotherGameOrOpenOnItsBehalf() throws Exception {
        var opened = new ArrayList<Long>();
        var damaged = new SaveEntry(7, SaveEntry.Status.DAMAGED, Optional.empty(), Optional.empty());
        var detail = new SaveEntry.Details(1, Instant.EPOCH, Optional.of(Side.GREEN), 128, 1,
                SaveEntry.Stage.ROUND_START, Optional.empty());
        var good = new SaveEntry(12, SaveEntry.Status.READY, Optional.of("dev"), Optional.of(detail));
        EventQueue.invokeAndWait(() -> {
            var panel = panel(new SavesPage(List.of(good, damaged), () -> { }, opened::add, entry -> { }));
            click(panel, 341, 250);
            click(panel, 1055, 616);
            assertTrue(opened.isEmpty());
            click(panel, 341, 180);
            click(panel, 1055, 616);
        });
        assertEquals(List.of(12L), opened);
    }

    @Test
    void deletionRequiresConfirmationAndBlocksTheListUnderneath() throws Exception {
        var chosen = new ArrayList<SaveEntry>();
        var removed = new ArrayList<SaveEntry>();
        var other = new SaveEntry(7, SaveEntry.Status.DAMAGED, Optional.empty(), Optional.empty());
        var target = new SaveEntry(11, SaveEntry.Status.UNSUPPORTED, Optional.of("2"), Optional.empty());
        EventQueue.invokeAndWait(() -> {
            var list = new SavesPage(List.of(other, target), () -> { }, number -> { }, chosen::add);
            var panel = panel(list);
            click(panel, 340, 250);
            click(panel, 350, 614);
            assertEquals(List.of(target), chosen);
            var dialog = new DeletePage(list, target, () -> panel.showPage(list), () -> removed.add(target));
            panel.showPage(dialog);
            paint(panel);
            click(panel, 340, 180);
            click(panel, 350, 614);
            click(panel, 510, 425);
            assertTrue(removed.isEmpty());
            click(panel, 350, 614);
            assertEquals(List.of(target, target), chosen);
            panel.showPage(dialog);
            paint(panel);
            dialog.back();
            assertTrue(removed.isEmpty());
            panel.showPage(dialog);
            paint(panel);
            click(panel, 760, 425);
        });
        assertEquals(List.of(target), removed);
    }

    @Test
    void deletionTargetsAVisibleRowAndKeepsTheNeighborAfterRefresh() throws Exception {
        var rows = LongStream.rangeClosed(1, 10).mapToObj(number ->
                new SaveEntry(number, SaveEntry.Status.DAMAGED, Optional.empty(), Optional.empty())).toList();
        var chosen = new ArrayList<SaveEntry>();
        EventQueue.invokeAndWait(() -> {
            var list = new SavesPage(rows, () -> { }, number -> { }, chosen::add);
            var panel = panel(list);
            list.wheel(340, 180, 3);
            paint(panel);
            click(panel, 350, 614);
            click(panel, 340, 535);
            click(panel, 350, 614);
            list.refresh(rows.subList(0, 9));
            paint(panel);
            click(panel, 350, 614);
        });
        assertEquals(List.of(rows.get(3), rows.get(9), rows.get(8)), chosen);
    }

    @Test
    void changingPageBetweenPressAndReleaseCancelsTheClick() throws Exception {
        var clicks = new AtomicInteger();
        EventQueue.invokeAndWait(() -> {
            Page page = sheet -> sheet.click(new Rectangle(10, 10, 100, 100), clicks::incrementAndGet);
            var panel = panel(page);
            send(panel, MouseEvent.MOUSE_PRESSED, 40, 40);
            panel.showPage(page);
            paint(panel);
            send(panel, MouseEvent.MOUSE_RELEASED, 40, 40);
            assertEquals(0, clicks.get());
            click(panel, 40, 40);
        });
        assertEquals(1, clicks.get());
    }

    private GamePanel panel(Page page) {
        var target = new GamePanel();
        target.showPage(page);
        target.setSize(1280, 720);
        paint(target);
        return target;
    }

    private void paint(GamePanel panel) {
        var g = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB).createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
    }

    private void click(GamePanel panel, int x, int y) {
        send(panel, MouseEvent.MOUSE_PRESSED, x, y);
        send(panel, MouseEvent.MOUSE_RELEASED, x, y);
        paint(panel);
    }

    private void send(GamePanel panel, int type, int x, int y) {
        panel.dispatchEvent(new MouseEvent(panel, type, 0, 0, x, y, 1, false, MouseEvent.BUTTON1));
    }
}
