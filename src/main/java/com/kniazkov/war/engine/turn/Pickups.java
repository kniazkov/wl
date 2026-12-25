package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Регистрация мест подбора после события и решения владельца рыцарей. */
public final class Pickups {
    private final GameState game;
    private final GameSnapshot snapshot;

    Pickups(GameState game) {
        this.game = game;
        snapshot = game.snapshot();
    }

    /**
     * Записывает результат уже разрешённого действия. При потере последнего замка учитывает выбытие.
     * Исполнитель вызывает метод после всего боя и обязательных сообщений, предшествующих подбору.
     * @param active сторона, чей ход продолжается
     * @param result мир после потерь, смены владельцев и окончательного размещения воинов
     * @param sites места боя и прибытия рыцарей в порядке событий
     * @return партия с учётом исхода, подбора и управления захваченным замком
     * @throws IllegalStateException если очередь приказов принадлежит другой стороне или занят другой этап
     * @throws IllegalArgumentException если подменена карта или версия правил
     */
    public GameState afterEvent(Side active, WorldState result, List<Cell> sites) {
        var elimination = game.elimination();
        elimination.checkAction(active, result);
        if (!result.snapshot().deployment().castleOwners().equals(snapshot.recruitment().keySet())) {
            return elimination.afterCapture(active, result, sites);
        }
        var pending = afterSites(result, sites);
        return game.transition(result, game.turn(), RoundMessages.EMPTY, snapshot.random(),
                snapshot.recruitment(), pending);
    }

    PendingPickups afterSites(WorldState result, List<Cell> sites) {
        var pending = snapshot.pendingPickups();
        for (Cell site : sites) {
            pending = pending.afterEvent(result, site);
        }
        return pending;
    }

    /**
     * Читает рыцарей и вещи из текущей позиции только для стороны, принимающей решение.
     * @param observer сторона наблюдателя
     * @return открытое предложение или пустой результат
     */
    public Optional<PickupView> view(Side observer) {
        var turn = game.turn();
        if (turn.phase() != TurnPhase.PICKUP || turn.side().orElseThrow() != observer) {
            return Optional.empty();
        }
        Cell site = snapshot.pendingPickups().queue(observer).getFirst();
        return Optional.of(game.world().bags().pickupView(observer, site));
    }

    /**
     * Отдаёт весь мешок единственному рыцарю и закрывает предложение одним действием.
     * @param side владелец рыцаря
     * @param expected место показанного предложения
     * @return партия перед следующим предложением или приказом
     * @throws IllegalStateException если нет такого предложения или рыцарей несколько
     */
    public GameState takeAll(Side side, Cell expected) {
        return collect(side, expected).state();
    }

    CommandExecution collect(Side side, Cell expected) {
        game.require(TurnPhase.PICKUP, side);
        var remaining = snapshot.pendingPickups().withoutFirst(side, expected);
        var current = view(side).orElseThrow();
        if (current.knights().size() != 1) {
            throw new IllegalStateException("Нужно выбрать рыцаря для подбора");
        }
        var indices = IntStream.range(0, current.bonuses().size()).boxed().collect(Collectors.toSet());
        var updated = game.world().bags().pickUp(side, current.knights().getFirst().id(), indices);
        return resume(side, updated, remaining);
    }

    /**
     * Переносит выбранные вещи из мешка в открытом окне нескольких рыцарей.
     * @param side действующая сторона
     * @param knight номер рыцаря в этом месте
     * @param indices строки мешка с нуля
     * @return партия с обновлённым составом окна
     */
    public GameState pickUp(Side side, UnitId knight, Set<Integer> indices) {
        requireKnight(side, knight);
        return keepOpen(game.world().bags().pickUp(side, knight, indices));
    }

    /**
     * Оставляет выбранные вещи в общем мешке для передачи другому рыцарю.
     * @param side действующая сторона
     * @param knight номер рыцаря в этом месте
     * @param indices строки среди вещей этого рыцаря с нуля
     * @return партия с обновлённым составом окна
     */
    public GameState drop(Side side, UnitId knight, Set<Integer> indices) {
        requireKnight(side, knight);
        return keepOpen(game.world().bags().drop(side, knight, indices));
    }

    private void requireKnight(Side side, UnitId knight) {
        game.require(TurnPhase.PICKUP, side);
        var knights = view(side).orElseThrow().knights();
        if (knights.size() == 1 || knights.stream().noneMatch(unit -> unit.id().equals(knight))) {
            throw new IllegalArgumentException("Нужен участник открытого окна нескольких рыцарей");
        }
    }

    private GameState keepOpen(WorldState updated) {
        return game.transition(updated, game.turn(), RoundMessages.EMPTY, snapshot.random(), snapshot.recruitment());
    }

    /**
     * Закрывает текущее окно. Остаток мешка и выполненные переносы сохраняются.
     * @param side сторона, принявшая решение
     * @param expected место показанного предложения
     * @return партия перед следующим предложением или приказом
     * @throws IllegalStateException если сторона, этап или место уже изменились
     */
    public GameState close(Side side, Cell expected) {
        return leave(side, expected).state();
    }

    CommandExecution leave(Side side, Cell expected) {
        game.require(TurnPhase.PICKUP, side);
        return resume(side, game.world(), snapshot.pendingPickups().withoutFirst(side, expected));
    }

    private CommandExecution resume(Side side, WorldState world, PendingPickups remaining) {
        TurnState next = TurnState.forSide(game.turn().round(), TurnPhase.ORDERS, side);
        var resumed = game.transition(world, next, RoundMessages.EMPTY, snapshot.random(),
                snapshot.recruitment(), remaining);
        var queue = snapshot.pendingPickups().resume();
        if (queue.isEmpty() || !resumed.turn().canIssueOrders(side)) {
            return CommandExecution.applied(resumed);
        }
        var result = Movement.run(resumed, side, queue, false);
        return CommandExecution.applied(result.state()).withEvents(result.events());
    }
}
