package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import java.util.List;

/**
 * Общедоступные места для поиска бонусов в одной позиции.
 * Каждый список строится при первом запросе. Содержимое мешков и описания наград не читаются.
 */
public final class ExplorationSites {
    private final WorldMap map;
    private final WorldSnapshot snapshot;
    private List<Cell> bagCells;
    private List<Cell> guardedRuinsCells;

    ExplorationSites(WorldMap map, WorldSnapshot snapshot) {
        this.map = map;
        this.snapshot = snapshot;
    }

    /** {@return неизменяемый список мест непустых мешков в порядке обхода карты} */
    public synchronized List<Cell> bagCells() {
        if (bagCells == null) {
            bagCells = snapshot.bags().keySet().stream().sorted(Cell.ROW_ORDER).toList();
        }
        return bagCells;
    }

    /** {@return неизменяемый список клеток охраняемых руин в порядке обхода карты} */
    public synchronized List<Cell> guardedRuinsCells() {
        if (guardedRuinsCells == null) {
            var taken = snapshot.takenRuins();
            guardedRuinsCells = map.objects(MapObject.Type.RUINS).stream()
                    .map(MapObject::origin)
                    .filter(cell -> !taken.contains(cell))
                    .toList();
        }
        return guardedRuinsCells;
    }
}
