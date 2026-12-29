package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;

/**
 * Веса соседних холмов, скал и леса: RIVER и WATER
 * не участвуют в нормировке окружающей суши.
 * @param hill вес холмов
 * @param stone вес гор
 * @param wood вес леса
 */
public record RiverWeights(float hill, float stone, float wood) {
    static RiverWeights at(LandscapeGeometry geography, int x, int y) {
        int tile = RasterScale.CELL_PIXELS;
        int col = Math.floorDiv(x, tile);
        int row = Math.floorDiv(y, tile);
        double total = .00001;
        double h = 0;
        double m = 0;
        double f = 0;
        int last = geography.size() - 1;
        for (int j = row - 4; j <= row + 4; j++) {
            for (int i = col - 4; i <= col + 4; i++) {
                var type = geography.terrain(new Cell(Math.clamp(i, 0, last), Math.clamp(j, 0, last)));
                if (!type.water()) {
                    int dx = Math.abs(x - i * tile - tile / 2);
                    int dy = Math.abs(y - j * tile - tile / 2);
                    double weight = weight(dx, dy);
                    total += weight;
                    h += type == Terrain.HILLS ? weight : 0;
                    m += type == Terrain.MOUNTAINS ? weight : 0;
                    f += type == Terrain.FOREST ? weight : 0;
                }
            }
        }
        return new RiverWeights((float) (h / total), (float) (m / total), (float) (f / total));
    }

    private static double weight(int dx, int dy) {
        return dx < 95 && dy < 95 ? Math.exp(-(dx * dx + dy * dy) / 790.0) : 0;
    }
}
