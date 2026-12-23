package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.view.library.CastleEntry;
import com.kniazkov.war.core.view.library.LibraryView;
import com.kniazkov.war.core.view.library.RuinsEntry;
import java.util.Optional;

/**
 * Общий для читателей справочник одной позиции. Исходные данные берём из описаний объектов.
 * Состояние позиции определяет, какие записи ещё можно прочитать.
 */
final class Library implements LibraryView {
    private final WorldMap map;
    private final RuinsState ruins;
    private final Deployment deployment;

    Library(WorldMap map, WorldSnapshot snapshot) {
        this.map = map;
        ruins = snapshot.ruins();
        deployment = snapshot.deployment();
    }

    @Override
    public Optional<RuinsEntry> ruins(Cell cell) {
        return map.objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.RUINS)
                .flatMap(object -> ruins.guarded(object.origin()))
                .map(spec -> new RuinsEntry(spec.guard(), spec.reward()));
    }

    @Override
    public Optional<CastleEntry> castle(Cell cell) {
        return map.objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.CASTLE)
                .map(object -> deployment.castle(object.origin()))
                .filter(castle -> castle.owner() == Owner.NEUTRAL)
                .map(castle -> new CastleEntry(castle.spec().initialArtifact()));
    }
}
