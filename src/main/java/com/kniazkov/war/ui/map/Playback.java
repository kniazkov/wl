package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.event.MoveEvent.Fight;
import com.kniazkov.war.core.event.MoveEvent.Walk;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.desk.Sheet;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Function;

/** Покадровый показ уже записанной команды. Таймер не обращается к правилам или генератору случайных чисел. */
final class Playback {
    private static final List<String> SPEED = List.of("0.5×", "1×", "2×", "4×", "8×");
    private static final List<Integer> DELAY = List.of(667, 333, 167, 83, 42);
    private final ArrayDeque<MoveEvent> events = new ArrayDeque<>();
    private final FrameTimer timer;
    private final boolean spectator;
    private final Camera camera;
    private final Runnable refresh;
    private Runnable repaint;
    private MapStacks stacks;
    private Runnable done;
    private int speed = 1;
    private int index;
    private DuelSequence battle;
    private Popup pause;
    private boolean held;
    private Runnable waiting;

    Playback(Camera camera, Runnable refresh, boolean spectator) {
        this(camera, refresh, spectator, FrameTimer::new);
    }

    Playback(Camera camera, Runnable refresh, boolean spectator, Function<Runnable, FrameTimer> clock) {
        this.spectator = spectator;
        this.refresh = refresh;
        this.camera = camera;
        timer = clock.apply(this::tick);
    }

    void begin(MapStacks armies, List<MoveEvent> actions, Runnable paint, Runnable complete) {
        repaint = paint;
        stacks = armies;
        done = complete;
        events.addAll(actions);
        start();
    }

    private void start() {
        index = 0;
        switch (events.getFirst()) {
            case Walk walk -> camera.move(walk.origin());
            case Fight fight -> {
                refresh.run();
                camera.move(fight.target());
                battle = new DuelSequence(fight, !spectator && stacks.observer() == fight.side(), speed);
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
            stacks.step(walk, from, to);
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
            events.clear();
            stacks = null;
            complete.run();
        }
    }

    boolean opposing() {
        return events.peekFirst() instanceof Walk walk && (spectator || walk.side() != stacks.observer());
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
