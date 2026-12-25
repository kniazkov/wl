package com.kniazkov.war.app;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.input.PlayerInput;
import com.kniazkov.war.ui.map.MapPage;
import java.awt.EventQueue;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

/** Связывает карту с очередью партии. Только одно действие может ждать записи в данный момент. */
final class Match implements AutoCloseable {
    private final GamePanel panel;
    private final CommandQueue queue;
    private final PlayerInput input;
    private final MapPage page;
    private final Runnable menu;
    private final Consumer<Exception> error;
    private long announced;
    private long shown;
    private boolean returned;
    private Side computer;
    private final CompletableFuture<DistanceAtlas> atlas;
    private CompletableFuture<ComputerTurn> turn;
    private Plan plan;
    private boolean busy;
    private boolean paused = true;
    private Runnable deferred;

    Match(long number, CommandQueue queue, GamePanel panel, Runnable pause, Runnable menu,
          Consumer<Exception> error) {
        this.queue = queue;
        this.panel = panel;
        this.menu = menu;
        this.error = error;
        var state = MapLoader.state(queue.current());
        var human = state.player().key().observer();
        var map = state.player().inspection().map();
        atlas = CompletableFuture.supplyAsync(() -> new DistanceAtlas(map, 16));
        page = new MapPage(number, state, this::submit, () -> suspend(pause), panel::refresh, this::finish);
        input = new PlayerInput(queue.commands(human), EventQueue::invokeLater, page);
        shown = state.player().key().revision();
        announced = shown;
        input.connect(queue.positions(human), position -> {
            announced = position.key().revision();
            showConfirmed();
        });
    }

    MapPage page() {
        return page;
    }

    void resume() {
        panel.showPage(page);
        paused = false;
        step();
    }

    void suspend(Runnable action) {
        paused = true;
        if (busy) {
            deferred = action;
            page.skip();
        } else {
            action.run();
        }
    }

    private void finish() {
        if (queue.current().game().turn().phase().terminal() || page.pauseBattle(this::stopWatching)) {
            return;
        }
        suspend(() -> {
            paused = false;
            if (queue.current().game().turn().phase().terminal()) {
                step();
            } else {
                page.confirmFinish(this::step);
            }
        });
    }

    private void stopWatching() {
        suspend(() -> {
            paused = false;
            var current = queue.current();
            submit(new CommandRequest(current.key(current.game().snapshot().human()), GameCommand.FINISH));
        });
    }

    private void submit(CommandRequest request) {
        if (!paused && !busy) {
            waitFor(input.submit(request), false);
        }
    }

    private void step() {
        if (busy || paused) {
            return;
        }
        var current = queue.current();
        var game = current.game();
        var player = current.forPlayer(game.snapshot().human());
        if (game.turn().phase() == TurnPhase.CLOSED) {
            menu.run();
        } else if (player.canIssueOrders() || player.pendingDecision().isPresent()) {
            computer = null;
        } else {
            var active = game.turn().side().map(current::forPlayer);
            if (active.isPresent() && interactive(active.orElseThrow())) {
                play(active.orElseThrow());
            } else {
                computer = null;
                waitFor(queue.advance(current), true);
            }
        }
    }

    private boolean interactive(PlayerPosition position) {
        return position.canIssueOrders() || position.pendingDecision().isPresent();
    }

    private void play(PlayerPosition position) {
        var side = position.key().observer();
        if (computer != side) {
            computer = side;
            turn = atlas.thenApply(ComputerTurn::new);
        }
        var request = plan != null && plan.key().equals(position.key()) ? plan.request() : decide(position);
        plan = null;
        var result = request.thenCompose(queue.commands(side)::submit);
        waitFor(result, !position.canIssueOrders());
    }

    private CompletableFuture<CommandRequest> decide(PlayerPosition position) {
        return turn.thenApplyAsync(ai -> new CommandRequest(position.key(), ai.next(position)));
    }

    private void anticipate(SessionPosition current) {
        var events = current.events();
        var game = current.game();
        if (computer == null || events.isEmpty() || !(events.getLast() instanceof MoveEvent.Fight fight)
                || fight.side() != computer || game.turn().side().orElse(null) != computer) {
            return;
        }
        var position = current.forPlayer(computer);
        if (interactive(position) && !interactive(current.forPlayer(game.snapshot().human()))) {
            plan = new Plan(position.key(), decide(position));
        }
    }

    private record Plan(PositionKey key, CompletableFuture<CommandRequest> request) {
    }

    private void waitFor(CompletionStage<CommandResult> result, boolean required) {
        busy = true;
        result.whenCompleteAsync((outcome, failure) -> {
            if (failure != null) {
                failed(new IllegalStateException(failure));
            } else if (required && !outcome.changed()) {
                failed(new IllegalStateException(outcome.toString()));
            } else {
                returned = true;
                showConfirmed();
            }
        }, EventQueue::invokeLater);
    }

    private void showConfirmed() {
        var current = queue.current();
        if (!returned || announced != current.revision()) {
            return;
        }
        returned = false;
        if (shown == announced) {
            complete();
        } else {
            shown = announced;
            if (!paused) {
                anticipate(current);
            }
            page.present(MapLoader.state(current), paused ? List.of() : current.events(),
                    panel::repaint, this::complete);
        }
    }

    private void failed(Exception problem) {
        if (deferred == null) {
            busy = false;
            error.accept(problem);
        } else {
            complete();
        }
    }

    private void complete() {
        busy = false;
        if (deferred == null) {
            step();
        } else {
            var action = deferred;
            deferred = null;
            action.run();
        }
    }

    @Override
    public void close() {
        paused = true;
        input.close();
        page.skip();
    }
}
