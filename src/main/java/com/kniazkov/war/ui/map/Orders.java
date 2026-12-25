package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import java.awt.Rectangle;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** Состояние выбора на карте и незавершённых диалогов существует только в окне. */
final class Orders {
    private final Camera camera;
    private final Squad squad;
    private final Consumer<CommandRequest> sink;
    private final Runnable refresh;
    private final Decisions decisions;
    private MapState state;
    private Popup popup;
    private boolean blocked;
    private Command sent;
    private String warning;

    Orders(Camera camera, Squad squad, Consumer<CommandRequest> sink, Runnable refresh) {
        this.camera = camera;
        this.squad = squad;
        this.sink = sink;
        this.refresh = refresh;
        decisions = new Decisions(camera, this::send);
    }

    void update(MapState next) {
        if (state != null && state.player().pendingDecision().isPresent()
                && next.player().pendingDecision().isEmpty()) {
            popup = null;
        }
        state = next;
        warning = null;
        if (sent == EndTurn.INSTANCE || sent instanceof CancelOrder) {
            squad.clear();
        }
        sent = null;
        if (next.player().canIssueOrders()) {
            squad.follow(view()).ifPresent(camera::move);
        }
        restore(next);
        refresh.run();
    }

    private void restore(MapState next) {
        var pending = next.player().pendingDecision();
        var old = popup;
        if (pending.isPresent()) {
            popup = decisions.open(pending.orElseThrow());
        } else if (popup instanceof Workshop town && state.castles().containsKey(town.town().castle())) {
            workshop(town.town().castle());
        } else if (popup instanceof Inventory && next.player().canIssueOrders() && !knights().isEmpty()) {
            inventory();
        } else {
            popup = null;
        }
        if (old instanceof Inventory previous && popup instanceof Inventory current) {
            current.reselect(previous);
        }
    }

    void block(boolean value) {
        blocked = value;
        refresh.run();
    }

    void reject(RejectionReason reason) {
        if (reason == RejectionReason.CONFIRMATION_REQUIRED && sent instanceof CastleCommand.Production change) {
            var previous = popup;
            popup = new Popup.Question("replace", s -> s.text("lostProgress"), "replaceYes", () -> {
                popup = previous;
                send(new CastleCommand.Production(change.castle(), change.product(), true));
            }, "back", () -> popup = previous);
        } else {
            warning = "reason." + reason;
        }
    }

    boolean ready() {
        return !blocked && popup == null && state.player().canIssueOrders();
    }

    boolean modal() {
        return popup != null;
    }

    boolean back() {
        if (popup == null) {
            return false;
        }
        if (!blocked) {
            popup.back();
            refresh.run();
        }
        return true;
    }

    void overlay(Sheet sheet) {
        if (popup != null) {
            popup.draw(sheet);
            if (blocked) {
                sheet.block();
            }
        }
        if (warning != null) {
            var area = new Rectangle((sheet.width() - 760) / 2, 54, 472, 38);
            sheet.pen().setColor(Ink.NIGHT);
            sheet.pen().fillRoundRect(area.x, area.y, area.width, area.height, 12, 12);
            Popup.line(sheet, sheet.text(warning), area, 4);
        }
    }

    private Inspection view() {
        return state.player().inspection();
    }

    void send(Command command) {
        if (!blocked) {
            warning = null;
            sent = command;
            sink.accept(new CommandRequest(state.player().key(), command));
        }
    }

    void click(Cell cell) {
        warning = null;
        if (!ready()) {
            return;
        }
        if (squad.selected() && !cell.equals(squad.cell())) {
            send(new FieldCommand.MoveTo(squad.members(), cell));
            return;
        }
        squad.look(cell);
        var group = view().ownStack(cell);
        if (group.isEmpty()) {
            workshop(cell);
        } else {
            var all = group.orElseThrow().units();
            if (all.size() <= 8) {
                squad.choose(cell, all);
            } else {
                popup = new Garrison(all, units -> {
                    squad.choose(cell, units);
                    popup = null;
                }, () -> popup = null);
            }
        }
        refresh.run();
    }

    void right(Cell cell) {
        warning = null;
        if (ready()) {
            if (!squad.shown().isEmpty()) {
                clear();
            } else {
                workshop(cell);
            }
            refresh.run();
        }
    }

    private void clear() {
        var waiting = awaiting();
        squad.clear();
        waiting.ifPresent(row -> send(new CancelOrder(row.order().members())));
    }

    boolean changedGroup() {
        return awaiting().filter(entry -> !entry.order().members().equals(squad.members())).isPresent();
    }

    void go() {
        if (changedGroup()) {
            squad.follow(view()).ifPresent(camera::move);
            refresh.run();
        } else {
            send(FieldCommand.Go.INSTANCE);
        }
    }

    Optional<OrderView> awaiting() {
        return view().ownOrders().stream().filter(entry -> entry.order().goal().awaiting()).findFirst();
    }

    void workshop(Cell cell) {
        var town = state.castles().get(cell);
        if (town != null) {
            popup = new Workshop(town, this::send, () -> popup = null);
        }
    }

    List<Unit> knights() {
        return view().ownStack(squad.cell()).stream().flatMap(stack -> stack.units().stream())
                .filter(unit -> unit.type().canCarryBonuses()).toList();
    }

    void inventory() {
        var bag = view().bag(squad.cell());
        popup = new Inventory(knights(), bag instanceof BagInspectionView.Opened open
                ? open.bag().bonuses() : List.of(), false, this::send, () -> popup = null);
    }

    void dismiss() {
        var members = squad.members();
        popup = new Popup.Question("dismiss", s -> s.text("dismissCount", members.size()), "dismiss", () -> {
            popup = null;
            send(new FieldCommand.Dismiss(members));
        }, "back", () -> popup = null);
    }

    void finish(Runnable resume) {
        popup = new Popup.Question("finish", s -> s.text("stopQuestion"), "finish", () -> {
            popup = null;
            send(GameCommand.FINISH);
        }, "return", () -> {
            popup = null;
            resume.run();
        });
        refresh.run();
    }
}
