package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.CastleProductionView;
import java.util.Optional;

/** Проверка прав на замок и стоимости изменений. */
public enum CastleManagement {
    /** Общий исполнитель без состояния. */
    INSTANCE;

    /**
     * Проверяет допустимость действия в текущей позиции.
     * @param game партия после проверки ключа
     * @param side отправитель
     * @param command действие игрока
     * @return результат и позиция для сеанса
     */
    public CommandExecution execute(GameState game, Side side, CastleCommand command) {
        var phase = game.turn().phase();
        if (phase != TurnPhase.CASTLE_PRODUCTION && phase != TurnPhase.ORDERS) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_PHASE);
        }
        if (game.turn().side().orElseThrow() != side) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_SIDE);
        }
        return switch (command) {
            case CastleCommand.Close.INSTANCE -> game.castleProduction().view(side)
                    .map(view -> CommandExecution.applied(game.castleProduction().close(side, view.castle())))
                    .orElseGet(() -> CommandExecution.rejected(game, RejectionReason.WRONG_PHASE));
            case CastleCommand.Upgrade upgrade -> view(game, side, upgrade.castle())
                    .map(view -> upgrade(game, side, view))
                    .orElseGet(() -> CommandExecution.rejected(game, RejectionReason.INVALID_TARGET));
            case CastleCommand.Production change -> view(game, side, change.castle())
                    .map(view -> produce(game, side, view, change))
                    .orElseGet(() -> CommandExecution.rejected(game, RejectionReason.INVALID_TARGET));
        };
    }

    private Optional<CastleProductionView> view(GameState game, Side side, Cell cell) {
        if (!game.world().map().contains(cell)) {
            return Optional.empty();
        }
        return management(game, cell).view(side)
                .filter(view -> view.castle().equals(game.world().bags().origin(cell)));
    }

    private CastleProduction management(GameState game, Cell cell) {
        return game.turn().phase() == TurnPhase.ORDERS ? game.castleProduction(cell) : game.castleProduction();
    }

    private CommandExecution upgrade(GameState game, Side side, CastleProductionView view) {
        if (!view.canUpgrade()) {
            return CommandExecution.rejected(game, RejectionReason.UNAVAILABLE);
        }
        return CommandExecution.applied(management(game, view.castle()).upgrade(side, view.castle()));
    }

    private CommandExecution produce(GameState game, Side side, CastleProductionView view,
                                     CastleCommand.Production command) {
        var product = command.product();
        if (product.isPresent() && (view.productionBlocked() || !view.products().contains(product.orElseThrow()))) {
            return CommandExecution.rejected(game, RejectionReason.UNAVAILABLE);
        }
        var changes = game.production();
        var plan = changes.plan(side, view.castle(), product);
        if (plan.requiresConfirmation() && !command.confirmed()) {
            return CommandExecution.rejected(game, RejectionReason.CONFIRMATION_REQUIRED);
        }
        var next = command.confirmed() ? changes.confirm(plan) : changes.apply(plan);
        return CommandExecution.changed(game, next);
    }
}
