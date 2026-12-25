package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.core.view.PlayerPosition;
import java.util.Map;
import java.util.Optional;

/**
 * Доступные человеку сведения из одной версии партии.
 * @param player позиция человека
 * @param gold золото человека
 * @param forecast прогноз следующей выплаты
 * @param castles доступное сейчас управление замками человека
 * @param active цвет, который ходит
 * @param observing человек наблюдает после выбывания
 */
public record MapState(PlayerPosition player, long gold, Budget forecast, Map<Cell, CastleProductionView> castles,
                       Optional<Side> active, boolean observing) {
    /** Фиксирует доступные действия. */
    public MapState {
        castles = Map.copyOf(castles);
    }
}
