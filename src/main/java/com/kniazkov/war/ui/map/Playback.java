package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.event.MoveEvent.Fight;
import com.kniazkov.war.core.event.MoveEvent.Walk;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.ui.desk.Sheet;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Покадровый показ уже записанной команды. Таймер не обращается к правилам или генератору случайных чисел. */
final class Playback {
    private static final List<String> SPEED = List.of("0.5×", "1×", "2×", "4×", "8×");
    private static final List<Integer> DELAY = List.of(667, 333, 167, 83, 42);
    private final Map<Cell, StackMarker> pieces = new HashMap<>();
    private final ArrayDeque<MoveEvent> events = new ArrayDeque<>();
    private final FrameTimer timer = new FrameTimer(this::tick);
    private final boolean spectator;
    private final Camera camera;
    private final Runnable refresh;
    private Runnable repaint;
    private Inspection before;
    private Runnable done;
    private int speed = 1;
    private int index;
    private DuelSequence battle;
    private Popup pause;
    private boolean held;
    private Runnable waiting;

    Playback(Camera camera, Runnable refresh, boolean spectator) {
        this.spectator = spectator;
        this.refresh = refresh;
        this.camera = camera;
    }

    void begin(Inspection view, List<MoveEvent> actions, Runnable paint, Runnable complete) {
        repaint = paint;
        before = view;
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
                refresh.run();
                camera.move(fight.target());
                battle = new DuelSequence(fight, !spectator && before.observer() == fight.side(), speed);
            }
        }
        schedule();
    }

    private void schedule() {
        repaint.run();
        timer.start(battle == null ? DELAY.get(speed) : battle.delay());
        if (held) {
            timer.pause();
        }
    }

    private void tick() {
        if (battle != null && !battle.finished()) {
            battle.advance();
            schedule();
        } else if (events.getFirst() instanceof Walk walk && index < walk.steps().size()) {
            var from = index == 0 ? walk.origin() : walk.steps().get(index - 1);
            var to = walk.steps().get(index++);
            adjust(walk, from, -walk.units().size());
            adjust(walk, to, walk.units().size());
            camera.move(to);
            schedule();
        } else {
            battle = null;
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

    boolean held() {
        return held;
    }

    /** Пауза между кадрами или до следующей команды, если текущая ещё записывается. */
    void toggle() {
        if (!spectator || pause != null) {
            return;
        }
        held = !held;
        if (held && playing()) {
            timer.pause();
        } else if (!held && playing()) {
            timer.resume();
        } else if (!held) {
            release();
        }
        refresh.run();
    }

    void ready(Runnable complete) {
        if (held) {
            waiting = complete;
        } else {
            complete.run();
        }
    }

    private void release() {
        if (waiting != null) {
            var next = waiting;
            waiting = null;
            next.run();
        }
    }

    void skip() {
        held = false;
        release();
        if (playing()) {
            timer.cancel();
            battle = null;
            pause = null;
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
        return events.peekFirst() instanceof Walk walk && (spectator || walk.side() != before.observer());
    }

    void column(Sheet sheet, Rectangle bar) {
        var walk = (Walk) events.getFirst();
        UnitCards.opposing(sheet, bar, walk.side(), walk.units());
    }

    List<Cell> remaining() {
        return events.peekFirst() instanceof Walk walk && !opposing()
                ? walk.steps().subList(index, walk.steps().size()) : List.of();
    }

    boolean controlsVisible() {
        return spectator && pause == null;
    }

    boolean fighting() {
        return battle != null;
    }

    boolean pauseBattle(Runnable stop) {
        if (battle == null) {
            return false;
        }
        if (pause != null) {
            pause.back();
        } else {
            if (!held) {
                timer.pause();
            }
            pause = new Popup.Question("finish", sheet -> sheet.text("stopQuestion"), "finish", stop, "return", () -> {
                pause = null;
                if (!held) {
                    timer.resume();
                }
                refresh.run();
            });
            refresh.run();
        }
        return true;
    }

    void overlay(Sheet sheet) {
        if (battle != null) {
            var current = battle;
            var box = new BattleWindow(current).draw(sheet, pause == null);
            boolean result = current.finished();
            sheet.tap(box, point -> clicked(current, result));
            if (pause != null) {
                pause.draw(sheet);
            }
        }
    }

    private void clicked(DuelSequence current, boolean result) {
        if (held || battle != current || pause != null || result != current.finished()) {
            return;
        }
        if (result) {
            tick();
        } else {
            current.result();
            schedule();
        }
    }

    String tempo() {
        return SPEED.get(speed);
    }

    void faster() {
        speed = (speed + 1) % SPEED.size();
    }
}
