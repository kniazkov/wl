package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.side.Side;
import java.util.List;

/** Доказуемо простой участок самостоятельного движения без объектов и других участников. */
public final class OrdinaryCell {
    private OrdinaryCell() {
    }

    /**
     * Проверяет пустую клетку, на которой одиночный воин имеет самостоятельную опору.
     * Для пары таких соседних клеток P03 допускает обычный шаг по цене его профиля:
     * посадка, высадка, нападение, подбор, исследование и ограничение вместимости исключены.
     * @param board неизменяемые сведения об остальных воинах
     * @param unit самостоятельно движущийся воин
     * @param profile его обычный профиль
     * @param cell проверяемая клетка
     * @return положительная цена либо минус один, если требуется общий расчёт
     */
    public static int price(RouteBoard board, Unit unit, MovementProfile profile, Cell cell) {
        var map = board.map();
        if (!(unit.owner() instanceof Side side) || !unit.type().canJoinGarrison() || !empty(board, side, cell)) {
            return -1;
        }
        if (!map.hasGround(cell) && !StackSupport.INSTANCE.unsupported(map, board.catalog(), cell,
                List.of(unit)).isEmpty()) {
            return -1;
        }
        return profile.entryCost(map, cell).orElse(-1);
    }

    private static boolean empty(RouteBoard board, Side side, Cell cell) {
        return board.map().objectAt(cell).isEmpty() && board.units(cell).isEmpty()
                && !board.hostile(cell, side) && !board.guarded(cell) && !board.bagPresent(cell);
    }
}
