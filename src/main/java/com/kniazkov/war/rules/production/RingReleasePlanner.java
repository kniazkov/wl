package com.kniazkov.war.rules.production;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.PlannedRelease;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.view.ReleaseView;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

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
            if (!view.map().contains(id)) {
                throw new IllegalArgumentException("Замок вне карты " + id);
            }
            MapObject castle = view.map().objectById(id)
                    .filter(object -> object.type() == MapObject.Type.CASTLE)
                    .filter(object -> view.ownerAt(id).orElse(Owner.NEUTRAL) == request.side())
                    .orElseThrow(() -> new IllegalArgumentException("Нет своего замка " + id));
            var destination = new ReleaseSearch(occupied, request).find(castle);
            destination.ifPresent(cell -> occupied.place(cell, request.side()));
            results.add(new PlannedRelease(request, destination));
        }
        return List.copyOf(results);
    }
}
