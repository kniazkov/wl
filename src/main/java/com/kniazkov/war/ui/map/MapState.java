package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.core.view.PlayerPosition;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Доступные человеку сведения из одной версии партии.
 * @param player позиция игрового окна
 * @param gold золото человека, в партии компьютеров ноль
 * @param forecast прогноз следующей выплаты человеку
 * @param castles доступное сейчас управление замками человека
 * @param active цвет, который ходит
 * @param observing человек наблюдает с начала либо после выбывания
 * @param canAct проверка возможности продолжить движение выбранной группой человека
 */
public record MapState(PlayerPosition player, long gold, Budget forecast, Map<Cell, CastleProductionView> castles,
                       Optional<Side> active, boolean observing, Predicate<Set<UnitId>> canAct) {
    /** Фиксирует доступные действия. */
    public MapState {
        castles = Map.copyOf(castles);
    }

    boolean free(Cell cell) {
        var view = player.inspection();
        return view.map().objectAt(cell).isEmpty() && view.ownerAt(cell).isEmpty()
                && view.bag(cell) == BagInspectionView.ABSENT;
    }
}
