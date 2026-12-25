package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Page;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.input.CommandControls;
import java.awt.Color;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** Карта одного сеанса. Все действия привязаны к версии, которую видит игрок. */
public final class MapPage implements Page, CommandControls {
    private final Runnable menu;
    private final Runnable finish;
    private final Landscape world;
    private final Overview mini;
    private final Routes routes;
    private final Camera camera;
    private final Playback playback;
    private final Squad squad;
    private final Orders orders;
    private final SidePanel buttons;
    private MapState state;
    private Cell temporary;
    private boolean top;

    /**
     * Открывает карту с фокусом на стартовом замке игрока или первого компьютера.
     * @param number номер партии
     * @param initial первая подтверждённая позиция
     * @param send передача команды в очередь
     * @param menu открыть игровое меню
     * @param refresh сбросить кнопки старого кадра
     * @param finish приостановить наблюдение перед запросом подтверждения
     */
    public MapPage(long number, MapState initial, Consumer<CommandRequest> send, Runnable menu,
                   Runnable refresh, Runnable finish) {
        this.menu = menu;
        this.finish = finish;
        state = initial;
        var view = initial.player().inspection();
        int size = view.map().size();
        var home = view.startingCastle().orElse(new Cell(size / 2, size / 2));
        camera = new Camera(size, home);
        playback = new Playback(camera, refresh, initial.player().key().spectator());
        squad = new Squad(home);
        var roads = RoadSegment.on(view.map());
        world = new Landscape(view, roads);
        mini = new Overview(view, roads);
        routes = new Routes(view.map());
        orders = new Orders(camera, squad, send, refresh);
        buttons = new SidePanel(number, squad, orders, menu, this::home, finish);
        orders.update(initial);
    }

    /**
     * Показывает принятую и записанную позицию, сохраняя режим миникарты.
     * @param next следующая позиция игрового окна
     * @param events события со времени предыдущего кадра
     * @param paint запрос перерисовки кадра
     * @param done можно переходить к следующему действию
     */
    public void present(MapState next, List<MoveEvent> events, Runnable paint, Runnable done) {
        if (events.isEmpty()) {
            update(next);
            playback.ready(done);
        } else {
            orders.block(true);
            var before = state.player().inspection();
            temporary = null;
            playback.begin(before, events, paint, () -> {
                if (!state.observing() && events.getLast() instanceof MoveEvent.Fight fight) {
                    squad.after(fight, before, next);
                }
                update(next);
                orders.block(false);
                done.run();
            });
        }
    }

    /** Заканчивает текущий показ перед открытием меню или выходом. */
    public void skip() {
        playback.skip();
    }

    /**
     * Останавливает показ на время подтверждения выхода зрителя.
     * @param stop действие при подтверждении
     * @return открыт ли сейчас бой
     */
    public boolean pauseBattle(Runnable stop) {
        return playback.pauseBattle(stop);
    }

    private void update(MapState next) {
        if (!state.player().key().equals(next.player().key())) {
            camera.transition(state.player(), next.player());
            state = next;
            var view = next.player().inspection();
            world.update(view);
            mini.update(view);
            orders.update(next);
        }
    }

    /**
     * Запрашивает подтверждение выхода зрителя между действиями компьютера.
     * @param resume продолжение партии при отказе
     */
    public void confirmFinish(Runnable resume) {
        orders.finish(resume);
    }

    @Override
    public void commandsBlocked(boolean blocked) {
        orders.block(blocked || playback.playing());
    }

    @Override
    public void showRejection(RejectionReason reason) {
        orders.reject(reason);
    }

    @Override
    public void draw(Sheet sheet) {
        int width = sheet.width() - 288;
        int height = sheet.height() - 96;
        camera.fit(width, height);
        var area = new Rectangle(0, 0, width, height);
        var view = state.player().inspection();
        world.draw(sheet.pen(), camera, area, squad.cell(), playback.markers(view));
        if (playback.playing()) {
            routes.trail(sheet.pen(), area, camera, playback.remaining());
        } else {
            routes.draw(sheet.pen(), area, camera, squad.orders(view));
        }
        if (!playback.playing() || playback.held() && !playback.fighting()) {
            sheet.surface(area, p -> camera.cell(p).filter(state::free).isPresent(), camera::drag,
                    p -> camera.cell(p).map(this::origin).ifPresent(orders::click));
        }
        var details = new MapDetails(view);
        bar(sheet, new Rectangle(0, height, width, 96), details);
        buttons.finances(sheet, width, state);
        mini.sidebar(sheet, camera, width + 16, state.player().key().spectator());
        buttons.draw(sheet, state, playback);
        inspection(sheet, width, height, details);
        playback.overlay(sheet);
        if (playback.controlsVisible() && temporary == null) {
            buttons.watch(sheet, state, playback);
        }
        if (!playback.playing()) {
            orders.overlay(sheet);
        }
    }

    private void bar(Sheet sheet, Rectangle bar, MapDetails details) {
        if (playback.opposing()) {
            playback.column(sheet, bar);
        } else if (squad.shown().isEmpty()) {
            details.draw(sheet, squad.cell(), bar);
        } else {
            UnitCards.draw(sheet, bar, squad.shown(), squad.members(), unit -> {
                if (orders.ready()) {
                    squad.toggle(unit);
                }
            });
        }
    }

    private void inspection(Sheet sheet, int width, int height, MapDetails details) {
        if (temporary != null && !orders.modal()) {
            sheet.block();
            var g = sheet.pen();
            g.setColor(new Color(255, 255, 255, 26));
            g.fillRect(0, 0, sheet.width(), sheet.height());
            int y = top ? 50 : height - 124;
            details.draw(sheet, temporary, new Rectangle(0, y, width, 96));
            g.setColor(Ink.GOLD);
            g.drawRect(0, y, width - 1, 95);
        }
    }

    @Override
    public void inspect(Optional<Point> point) {
        temporary = null;
        if (!orders.modal() && !playback.playing()) {
            point.flatMap(camera::cell).map(this::origin).ifPresent(cell -> {
                var view = state.player().inspection();
                if (view.castle(cell).isPresent() || view.stack(cell).isPresent() || view.ruins(cell).isPresent()
                        || state.observing() && view.ownerAt(cell).isPresent()) {
                    temporary = cell;
                    top = point.orElseThrow().y > camera.height() / 2;
                } else {
                    orders.right(cell);
                }
            });
        }
    }

    private void home() {
        state.player().inspection().startingCastle().ifPresent(camera::move);
    }

    private Cell origin(Cell cell) {
        return state.player().inspection().map().objectAt(cell).map(site -> site.origin()).orElse(cell);
    }

    @Override
    public void back() {
        if (temporary == null && (playback.playing() || !orders.back())) {
            if (state.observing()) {
                finish.run();
            } else if (!playback.fighting()) {
                menu.run();
            }
        }
    }

    @Override
    public void key(int code) {
        if (temporary != null || orders.modal()) {
            return;
        }
        if (code == KeyEvent.VK_SPACE) {
            playback.toggle();
        } else if (!playback.fighting()) {
            navigate(code);
        }
    }

    private void navigate(int code) {
        switch (code) {
            case KeyEvent.VK_UP -> camera.pan(0, -1);
            case KeyEvent.VK_DOWN -> camera.pan(0, 1);
            case KeyEvent.VK_LEFT -> camera.pan(-1, 0);
            case KeyEvent.VK_RIGHT -> camera.pan(1, 0);
            case KeyEvent.VK_HOME -> home();
            default -> { }
        }
    }
}
