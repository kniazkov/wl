package com.kniazkov.war.ai.graph;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.view.CastleInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OwnCastleView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Вершины замков с одним ключом на четыре клетки; свои и чужие свойства различаются типами. */
record CastleFacts(Map<Cell, OwnCastleView> own, Map<Cell, CastleInspectionView> other,
                   Optional<Cell> starting, List<Cell> ownCells) {
    CastleFacts {
        own = Map.copyOf(own);
        other = Map.copyOf(other);
        ownCells = List.copyOf(ownCells);
    }

    static CastleFacts capture(Inspection view) {
        Map<Cell, OwnCastleView> own = new HashMap<>();
        Map<Cell, CastleInspectionView> other = new HashMap<>();
        for (var object : view.map().objects(MapObject.Type.CASTLE)) {
            var cell = object.origin();
            view.ownCastle(cell).ifPresent(castle -> own.put(cell, castle));
            view.castle(cell).ifPresent(castle -> other.put(cell, castle));
        }
        return new CastleFacts(own, other, view.startingCastle(), view.ownCastleCells());
    }
}
