package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.Optional;

/**
 * Управление одним своим замком в текущей позиции. После захвата замок задаёт снимок партии,
 * при ручном открытии его выбирает владелец. Принятые решения сохраняются в обоих случаях.
 */
public final class CastleProduction {
    private final GameState game;
    private final TurnPhase phase;
    private final Optional<Cell> site;

    CastleProduction(GameState game) {
        this.game = game;
        phase = TurnPhase.CASTLE_PRODUCTION;
        site = game.snapshot().pendingCastle();
    }

    CastleProduction(GameState game, Cell cell) {
        this.game = game;
        phase = TurnPhase.ORDERS;
        site = origin(cell);
    }

    /**
     * Показывает сведения о выбранном замке только действующему владельцу.
     * @param observer сторона наблюдателя
     * @return состояние окна или пустой результат, если управление недоступно
     */
    public Optional<CastleProductionView> view(Side observer) {
        return controlledBy(observer).map(castle -> {
            var funds = game.world().economy().of(observer);
            return new CastleProductionView(site.orElseThrow(), castle.spec().products(), castle.order(),
                    funds.productionBlocked(), castle.spec().tax(), castle.fortification(),
                    castle.upgradeCost(game.turn().round()), funds.gold());
        });
    }

    /**
     * Выбирает тип войск без потери прогресса у человека. Для смены с подтверждением служит
     * {@link GameState#production()}.
     * @param side владелец замка
     * @param cell клетка показанного замка
     * @param type тип из списка производства
     * @return партия с выбранным заказом на прежнем этапе
     * @throws IllegalStateException если нужен ответ на предупреждение или замок недоступен
     */
    public GameState order(Side side, Cell cell, UnitType type) {
        requireCastle(side, cell);
        return game.orderProduction(side, cell, type);
    }

    /**
     * Выбирает «Без производства», в том числе при блокировке новых заказов.
     * @param side владелец замка
     * @param cell клетка показанного замка
     * @return партия без заказа на прежнем этапе
     * @throws IllegalStateException если нужен ответ на предупреждение или замок недоступен
     */
    public GameState stop(Side side, Cell cell) {
        requireCastle(side, cell);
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
     * Завершает управление после захвата. Ручное закрытие не меняет позицию.
     * @param side владелец замка
     * @param cell клетка показанного замка
     * @return партия перед следующим приказом той же стороны
     * @throws IllegalStateException если сторона не управляет указанным замком
     */
    public GameState close(Side side, Cell cell) {
        requireCastle(side, cell);
        if (phase == TurnPhase.ORDERS) {
            return game;
        }
        var next = TurnState.forSide(game.turn().round(), TurnPhase.ORDERS, side);
        return game.transition(game.world(), next, RoundMessages.EMPTY);
    }

    void requireCastle(Side side, Cell cell) {
        if (controlledBy(side).isEmpty() || !site.equals(origin(cell))) {
            throw new IllegalStateException("Управление этим замком недоступно");
        }
    }

    private Optional<CastleState> controlledBy(Side side) {
        if (game.turn().phase() != phase || game.turn().side().orElseThrow() != side) {
            return Optional.empty();
        }
        return site.map(game.world().castles()::at).filter(castle -> castle.owner() == side);
    }

    private Optional<Cell> origin(Cell cell) {
        return game.world().map().objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.CASTLE)
                .map(MapObject::origin);
    }
}
