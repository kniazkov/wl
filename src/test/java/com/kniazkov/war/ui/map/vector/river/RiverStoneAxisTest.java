package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверка реального стыка, где важен исходный порядок проекции. */
final class RiverStoneAxisTest {
    @Test
    void branchTieKeepsRawProjectionWinnerThenOrientsByCanonicalMetric() {
        // Независимый JS oracle реальной смешанной карты обнаружил
        // стык с равными проекциями: обратный расчёт хорд выбирал 87.9°.
        var builder = RiverCases.mixed();
        RiverCases.river(builder, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        builder.terrain(new Cell(15, 17), Terrain.WATER);
        var axis = new RiverStoneAxis(new RiverPerspective(RiverCases.geometry(builder.build())));
        var stone = new RiverStoneCandidate(555, 522, 555.0671888988201, 521.5412724728357, 1.5, 3);
        assertTrue(axis.river(stone));
        assertEquals(1.6066415047875842, axis.direction(stone), 1e-12);
        assertEquals(92.1, RiverStoneWake.of(stone, axis.direction(stone)).angle());
    }
}
