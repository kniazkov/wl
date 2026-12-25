package com.kniazkov.war.ai.graph;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.view.library.CastleEntry;
import com.kniazkov.war.core.view.library.LibraryView;
import com.kniazkov.war.core.view.library.RuinsEntry;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Копия только доступных записей справочника; исходный справочник ядра не сохраняется. */
record LibraryFacts(WorldMap map, Map<Cell, RuinsEntry> ruins, Map<Cell, CastleEntry> castles)
        implements LibraryView {
    LibraryFacts {
        ruins = Map.copyOf(ruins);
        castles = Map.copyOf(castles);
    }

    static LibraryFacts capture(WorldMap map, LibraryView book) {
        Map<Cell, RuinsEntry> ruins = new HashMap<>();
        Map<Cell, CastleEntry> castles = new HashMap<>();
        for (var object : map.objects(MapObject.Type.RUINS)) {
            book.ruins(object.origin()).ifPresent(entry -> ruins.put(object.origin(), entry));
        }
        for (var object : map.objects(MapObject.Type.CASTLE)) {
            book.castle(object.origin()).ifPresent(entry -> castles.put(object.origin(), entry));
        }
        return new LibraryFacts(map, ruins, castles);
    }

    @Override
    public Optional<RuinsEntry> ruins(Cell cell) {
        return map.objectAt(cell).flatMap(object -> Optional.ofNullable(ruins.get(object.origin())));
    }

    @Override
    public Optional<CastleEntry> castle(Cell cell) {
        return map.objectAt(cell).flatMap(object -> Optional.ofNullable(castles.get(object.origin())));
    }
}
