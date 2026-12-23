package com.kniazkov.war.rules.production;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.PlannedRelease;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.ReleaseView;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/**
 * Учитывает каждый успешный выпуск до начала следующего поиска.
 */
enum RingReleasePlanner implements ReleasePlanner {
    INSTANCE;

    private static final Comparator<ReleaseRequest> ORDER = Comparator.comparing(ReleaseRequest::side)
            .thenComparingInt(request -> request.castle().y())
            .thenComparingInt(request -> request.castle().x());

    @Override
    public List<PlannedRelease> plan(ReleaseView view, Collection<ReleaseRequest> requests) {
        var occupied = new ReleaseOccupancy(view);
        var results = new ArrayList<PlannedRelease>(requests.size());
        var seen = new HashSet<Cell>();
        for (ReleaseRequest request : requests.stream().sorted(ORDER).toList()) {
            Cell id = request.castle();
            if (!seen.add(id)) {
                throw new IllegalArgumentException("Два выпуска из одного замка " + id);
            }
            MapObject castle = castleOf(view, request.side(), id);
            var destination = new ReleaseSearch(occupied, request.side(), request.type()).find(castle);
            destination.ifPresent(cell -> occupied.place(cell, request.side()));
            results.add(new PlannedRelease(request, destination));
        }
        return List.copyOf(results);
    }

    @Override
    public Optional<List<Cell>> planGroup(ReleaseView view, Side side, Cell castle, List<UnitType> group) {
        if (group.isEmpty()) {
            throw new IllegalArgumentException("Не задан состав группы");
        }
        MapObject origin = castleOf(view, side, castle);
        var occupied = new ReleaseOccupancy(view);
        var cells = new ArrayList<Cell>(group.size());
        for (UnitType type : group) {
            var destination = new ReleaseSearch(occupied, side, type).find(origin);
            if (destination.isEmpty()) {
                return Optional.empty();
            }
            Cell cell = destination.orElseThrow();
            occupied.place(cell, side);
            cells.add(cell);
        }
        return Optional.of(List.copyOf(cells));
    }

    private static MapObject castleOf(ReleaseView view, Side side, Cell id) {
        if (!view.map().contains(id)) {
            throw new IllegalArgumentException("Замок вне карты " + id);
        }
        return view.map().objectById(id)
                .filter(object -> object.type() == MapObject.Type.CASTLE)
                .filter(object -> view.ownerAt(id).orElse(Owner.NEUTRAL) == side)
                .orElseThrow(() -> new IllegalArgumentException("Нет своего замка " + id));
    }
}
