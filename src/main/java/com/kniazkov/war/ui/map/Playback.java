package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.event.MoveEvent.Fight;
import com.kniazkov.war.core.event.MoveEvent.Walk;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.Timer;

/** Покадровый показ уже записанной команды. Таймер не обращается к правилам или генератору случайных чисел. */
final class Playback {
    private static final List<String> SPEED = List.of("0.5×", "1×", "2×", "4×", "8×");
    private static final List<Integer> DELAY = List.of(667, 333, 167, 83, 42);
    private final Map<Cell, StackMarker> pieces = new HashMap<>();
    private final ArrayDeque<MoveEvent> events = new ArrayDeque<>();
    private final Timer timer = new Timer(0, event -> tick());
    private final Camera camera;
    private Runnable repaint;
    private Inspection before;
    private Runnable done;
    private int speed = 1;
    private int index;
    private Fight report;

    Playback(Camera camera) {
        this.camera = camera;
        timer.setRepeats(false);
    }

    void begin(Inspection view, List<MoveEvent> actions, Runnable paint, Runnable complete) {
        repaint = paint;
        before = view;
        report = null;
        done = complete;
        events.addAll(actions);
        view.stackMarkers().forEach(marker -> pieces.put(marker.origin(), marker));
        start();
    }

    private void start() {
        index = 0;
        switch (events.getFirst()) {
            case Walk walk -> camera.move(walk.origin());
            case Fight fight -> {
                camera.move(fight.target());
                report = fight;
            }
        }
        schedule();
    }

    private void schedule() {
        repaint.run();
        timer.setInitialDelay(DELAY.get(speed) * (report == null ? 1 : 5));
        timer.restart();
    }

    private void tick() {
        if (events.getFirst() instanceof Walk walk && index < walk.steps().size()) {
            var from = index == 0 ? walk.origin() : walk.steps().get(index - 1);
            var to = walk.steps().get(index++);
            adjust(walk, from, -walk.units().size());
            adjust(walk, to, walk.units().size());
            camera.move(to);
            schedule();
        } else {
            events.removeFirst();
            if (events.isEmpty()) {
                skip();
            } else {
                start();
            }
        }
    }

    private void adjust(Walk walk, Cell cell, int delta) {
        int count = pieces.containsKey(cell) ? pieces.get(cell).size() + delta : delta;
        if (count > 0) {
            boolean town = before.map().objectAt(cell).filter(site -> site.type() == MapObject.Type.CASTLE).isPresent();
            pieces.put(cell, new StackMarker(cell, walk.side(), count, town));
        } else {
            pieces.remove(cell);
        }
    }

    boolean playing() {
        return done != null;
    }

    void skip() {
        if (playing()) {
            timer.stop();
            var complete = done;
            done = null;
            pieces.clear();
            events.clear();
            before = null;
            complete.run();
        }
    }

    Iterable<StackMarker> markers(Inspection view) {
        return playing() ? pieces.values() : view.stackMarkers();
    }

    boolean opposing() {
        return events.peekFirst() instanceof Walk walk && walk.side() != before.observer();
    }

    void column(Sheet sheet, Rectangle bar) {
        var walk = (Walk) events.getFirst();
        UnitCards.opposing(sheet, bar, walk.side(), walk.units());
    }

    List<Cell> remaining() {
        return events.peekFirst() instanceof Walk walk && !opposing()
                ? walk.steps().subList(index, walk.steps().size()) : List.of();
    }

    void clearReport() {
        report = null;
    }

    void report(Sheet sheet) {
        if (report != null) {
            var box = new Rectangle((sheet.width() - 858) / 2, 54, 570, 40);
            sheet.pen().setColor(Ink.NIGHT);
            sheet.pen().fillRoundRect(box.x, box.y, box.width, box.height, 12, 12);
            String name = sheet.text("side." + report.side());
            String result = sheet.text(report.success() ? "won" : "repelled", name);
            String losses = sheet.text("losses", report.attackers(), report.defenders());
            if (report.ruins()) {
                losses = sheet.text(report.success() ? "empty" : "guarded");
            }
            Popup.line(sheet, result + "    ·    " + losses, box, 5);
        }
    }

    String tempo() {
        return SPEED.get(speed);
    }

    void faster() {
        speed = (speed + 1) % SPEED.size();
    }
}
