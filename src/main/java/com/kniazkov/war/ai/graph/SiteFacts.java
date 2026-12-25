package com.kniazkov.war.ai.graph;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.core.view.library.LibraryView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Доступные сведения о руинах, мешках и библиотеке в одной позиции. */
record SiteFacts(Map<Cell, BagInspectionView> bags, Map<Cell, RuinsInspectionView> ruins,
                 Optional<LibraryView> library, List<Cell> bagCells, List<Cell> guardedRuins) {
    SiteFacts {
        bags = Map.copyOf(bags);
        ruins = Map.copyOf(ruins);
        bagCells = List.copyOf(bagCells);
        guardedRuins = List.copyOf(guardedRuins);
    }

    static SiteFacts capture(Inspection view) {
        Map<Cell, BagInspectionView> bags = new HashMap<>();
        for (var cell : view.bagCells()) {
            bags.put(cell, view.bag(cell));
        }
        Map<Cell, RuinsInspectionView> ruins = new HashMap<>();
        for (var object : view.map().objects(MapObject.Type.RUINS)) {
            ruins.put(object.origin(), view.ruins(object.origin()).orElseThrow());
        }
        var library = view.library().<LibraryView>map(book -> LibraryFacts.capture(view.map(), book));
        return new SiteFacts(bags, ruins, library, view.bagCells(), view.guardedRuinsCells());
    }
}
