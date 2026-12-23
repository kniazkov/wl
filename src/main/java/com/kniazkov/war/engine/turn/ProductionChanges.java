package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionChange;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Optional;

/** Подготовка и исполнение решения владельца о производстве в одном замке. */
public final class ProductionChanges {
    private final GameState game;

    ProductionChanges(GameState game) {
        this.game = game;
    }

    /**
     * Проверяет выбор до показа предупреждения. Повторный выбор сохраняет прежний заказ.
     * @param side действующая сторона
     * @param cell любая из четырёх клеток своего замка
     * @param type выбранный тип или пустое значение для остановки
     * @return предложение без изменения позиции и снимка партии
     * @throws IllegalArgumentException если замок чужой или тип недоступен в этом замке
     * @throws IllegalStateException если сейчас нельзя сделать такой выбор
     */
    public ProductionChange plan(Side side, Cell cell, Optional<UnitType> type) {
        if (game.turn().phase() == TurnPhase.CASTLE_PRODUCTION) {
            game.castleProduction().requireCastle(side, cell);
        } else {
            game.require(TurnPhase.ORDERS, side);
        }
        var castles = game.world().castles();
        var castle = castles.at(cell);
        if (castle.owner() != side) {
            throw new IllegalArgumentException("Замок не принадлежит стороне " + side);
        }
        if (type.isPresent() && game.world().economy().of(side).productionBlocked()) {
            throw new IllegalStateException("Производство заблокировано для стороны " + side);
        }
        var requested = type.flatMap(unit -> castle.producing(unit).order());
        return new Proposal(game, castles.origin(cell), side, castle.order(), requested);
    }

    /**
     * Выполняет выбор без предупреждения, в том числе для ИИ.
     * @param change предложение для текущей позиции
     * @return партия после принятого решения
     * @throws IllegalStateException если предложение устарело или нужно подтверждение человека
     */
    public GameState apply(ProductionChange change) {
        return execute(change, false);
    }

    /**
     * Принимает именно тот выбор, который был показан человеку.
     * @param change подтверждённое предложение
     * @return партия после смены заказа или остановки производства
     * @throws IllegalStateException если с момента выбора позиция изменилась или была загружена заново
     */
    public GameState confirm(ProductionChange change) {
        return execute(change, true);
    }

    private GameState execute(ProductionChange change, boolean confirmed) {
        var castles = game.world().castles();
        if (!(change instanceof Proposal proposal) || proposal.source() != game
                || !castles.at(change.castle()).order().equals(change.current())) {
            throw new IllegalStateException("Предложение сменить заказ устарело");
        }
        if (!confirmed && change.requiresConfirmation()) {
            throw new IllegalStateException("Нужно подтвердить потерю прогресса производства");
        }
        var updated = change.requested()
                .map(order -> castles.order(change.owner(), change.castle(), order.type()))
                .orElseGet(() -> castles.stop(change.owner(), change.castle()));
        if (updated == game.world()) {
            return game;
        }
        return game.transition(updated, game.turn(), RoundMessages.EMPTY);
    }

    /** Привязка к исходной позиции исключает перенос ответа между партиями и ветвями расчёта. */
    private record Proposal(GameState source, Cell castle, Side owner, Optional<ProductionOrder> current,
                            Optional<ProductionOrder> requested) implements ProductionChange {
        @Override
        public boolean requiresConfirmation() {
            return owner == source.snapshot().human() && lostRounds() > 0;
        }
    }
}
