package com.kniazkov.war.engine.visibility;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.CastleInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.TaxView;
import com.kniazkov.war.core.view.library.LibraryView;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Отбирает сведения для осмотра карты без передачи игроку полного состояния мира. */
public final class PositionInspection implements Inspection {
    private final WorldState world;
    private final Side observer;
    private final TaxView taxes;
    private final Optional<LibraryView> library;

    /**
     * Фиксирует доступ к налогам и справочнику на момент осмотра.
     * @param world неизменяемая позиция
     * @param observer сторона, от лица которой выполняются все запросы
     */
    public PositionInspection(WorldState world, Side observer) {
        this.world = Objects.requireNonNull(world, "world");
        this.observer = Objects.requireNonNull(observer, "observer");
        taxes = world.castles().taxes(observer);
        library = world.library(observer);
    }

    @Override
    public Optional<CastleInspectionView> castle(Cell cell) {
        return world.map().objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.CASTLE)
                .map(MapObject::origin)
                .flatMap(this::inspectCastle);
    }

    private Optional<CastleInspectionView> inspectCastle(Cell origin) {
        var castle = world.castles().at(origin);
        if (castle.owner() == observer) {
            return Optional.empty();
        }
        return Optional.of(new CastleInspectionView(origin, castle.owner(), castle.fortification(),
                garrison(origin), castle.spec().products(), taxes.knownAt(origin),
                library.flatMap(book -> book.castle(origin))));
    }

    private List<UnitType> garrison(Cell origin) {
        return world.troops().stackAt(origin).stream()
                .flatMap(stack -> stack.members().stream())
                .map(id -> world.unit(id).orElseThrow().type())
                .toList();
    }
}
