package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.movement.RouteBoard;
import java.util.List;
import java.util.Optional;

/** Обычный порядок вынужденного отступления, после занятия цели победителями. */
public final class RetreatSite {
    private RetreatSite() {
    }

    /**
     * Ищет первую допустимую клетку для одного спасённого защитника.
     * @param board позиция после размещения победителей и предыдущих отступивших
     * @param site место боя
     * @param knight спасённый рыцарь
     * @return доступное место либо отсутствие отступления
     */
    public static Optional<Cell> choose(RouteBoard board, Cell site, Unit knight) {
        var side = (Side) knight.owner();
        for (var cell : board.neighbors(site)) {
            if (!board.hostile(cell, side) && !board.guarded(cell) && board.fits(cell, 1)
                    && board.supports(cell, List.of(knight))) {
                return Optional.of(cell);
            }
        }
        return Optional.empty();
    }
}
