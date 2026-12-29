package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.WorldBounds;

/** Дешёвое строго консервативное исключение далёкой суши и глубоких открытых вод. */
record WaterNeighborhood(boolean water, boolean land) {
    // Три клетки = 108 px, существенно больше blur 34, амплитуды шума
    // < 16, радиуса isolated 24 и любой береговой детали (до 26 px).
    // Если до другой стороны больше 108 px по одной оси, даже в наиболее
    // близком отсчёте blur исходное поле имеет модуль >= 74; поправка
    // isolated там невозможна. Значит ни берег, ни корни, ни детали
    // не могут зависеть от другой стороны.
    private static final int HALO = 3;

    static WaterNeighborhood of(WaterTopology topology, WorldBounds area) {
        int size = topology.geography().size();
        int left = Math.clamp((int) Math.floor(area.left()) - HALO, 0, size - 1);
        int right = Math.clamp((int) Math.ceil(area.right()) + HALO, 1, size);
        int top = Math.clamp((int) Math.floor(area.top()) - HALO, 0, size - 1);
        int bottom = Math.clamp((int) Math.ceil(area.bottom()) + HALO, 1, size);
        boolean water = false;
        boolean land = false;
        for (int y = top; y < bottom; y++) {
            WaterTopology.checkpoint();
            for (int x = left; x < right; x++) {
                if (topology.clampedTerrain(x, y) == Terrain.WATER) {
                    water = true;
                } else {
                    land = true;
                }
                if (water && land) {
                    return new WaterNeighborhood(true, true);
                }
            }
        }
        return new WaterNeighborhood(water, land);
    }
}
