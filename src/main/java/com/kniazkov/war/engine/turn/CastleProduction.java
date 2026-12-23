package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.CastleProductionView;
import java.util.Optional;

/** Управление одним захваченным замком после подбора. Каждый выбор сохраняется до закрытия окна. */
public final class CastleProduction {
    private final GameState game;
    private final GameSnapshot snapshot;

    CastleProduction(GameState game) {
        this.game = game;
        snapshot = game.snapshot();
    }

    /**
     * Отдаёт владельцу актуальные данные только после открытия окна.
     * @param observer сторона наблюдателя
     * @return состояние окна или пустой результат
     */
    public Optional<CastleProductionView> view(Side observer) {
        if (game.turn().phase() != TurnPhase.CASTLE_PRODUCTION || observer != snapshot.human()) {
            return Optional.empty();
        }
        var site = snapshot.pendingCastle().orElseThrow();
        var castle = game.world().castles().at(site);
        var funds = game.world().economy().of(observer);
        return Optional.of(new CastleProductionView(site, castle.spec().products(), castle.order(),
                funds.productionBlocked(), castle.spec().tax(), castle.fortification(),
                castle.upgradeCost(game.turn().round()), funds.gold()));
    }

    /**
     * Выбирает тип войск, начиная подготовку с нуля.
     * @param side владелец замка
     * @param cell клетка показанного замка
     * @param type тип из списка производства
     * @return партия с выбранным заказом и открытым окном
     */
    public GameState order(Side side, Cell cell, UnitType type) {
        game.require(TurnPhase.CASTLE_PRODUCTION, side);
        return game.orderProduction(side, cell, type);
    }

    /**
     * Выбирает «Без производства», в том числе при блокировке новых заказов.
     * @param side владелец замка
     * @param cell клетка показанного замка
     * @return партия без заказа и с открытым окном
     */
    public GameState stop(Side side, Cell cell) {
        game.require(TurnPhase.CASTLE_PRODUCTION, side);
        var changes = game.production();
        return changes.apply(changes.plan(side, cell, Optional.empty()));
    }

    /**
     * Подтверждает улучшение укреплений по правилам текущего раунда.
     * @param side владелец замка
     * @param cell клетка показанного замка
     * @return партия после оплаты с прежним выбором производства
     */
    public GameState upgrade(Side side, Cell cell) {
        requireCastle(side, cell);
        var updated = game.world().castles().recordUpgrade(side, cell, game.turn().round());
        return game.transition(updated, game.turn(), RoundMessages.EMPTY);
    }

    /**
     * Закрывает окно с последним сделанным выбором, в том числе без заказа.
     * @param side владелец замка
     * @param cell клетка показанного замка
     * @return партия перед следующим приказом той же стороны
     * @throws IllegalStateException если окно не открыто для этой стороны или замка
     */
    public GameState close(Side side, Cell cell) {
        requireCastle(side, cell);
        var next = TurnState.forSide(game.turn().round(), TurnPhase.ORDERS, side);
        return game.transition(game.world(), next, RoundMessages.EMPTY);
    }

    void requireCastle(Side side, Cell cell) {
        game.require(TurnPhase.CASTLE_PRODUCTION, side);
        var origin = game.world().map().objectAt(cell);
        if (origin.isEmpty() || !origin.orElseThrow().origin().equals(snapshot.pendingCastle().orElseThrow())) {
            throw new IllegalStateException("Открыто управление другим замком");
        }
    }
}
