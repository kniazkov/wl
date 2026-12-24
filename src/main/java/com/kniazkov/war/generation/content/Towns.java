package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.generation.content.ContentResult.Variant;
import com.kniazkov.war.generation.roads.RoadResult;
import com.kniazkov.war.generation.roads.Shipping;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/** Общие жребии расстановки и допустимые варианты размещения производителей слонов. */
final class Towns {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private final List<Town> towns = new ArrayList<>();

    Towns(RoadResult.Ready roads, Geography geography, Shipping shipping) {
        var terrain = roads.placement().terrain();
        var controls = new HashSet<Cell>();
        for (var pass : terrain.passes()) {
            controls.add(pass.first());
            controls.add(pass.second());
        }
        var land = terrain.land();
        for (var castle : roads.map().objects(Type.CASTLE)) {
            Cell cell = castle.origin();
            int number = land.island(cell).orElseThrow();
            boolean special = geography != Geography.ARCHIPELAGO && 10 * land.areas().get(number - 1) <= land.land();
            boolean start = roads.placement().starts().contains(cell);
            towns.add(new Town(cell, start, shipping.ports().contains(cell), special,
                    Vicinity.around(roads.map(), cell, controls)));
        }
    }

    boolean served() {
        return towns.stream().noneMatch(town -> town.island() && (!town.port() || town.start()));
    }

    List<Variant> variants(SplittableRandom source, Map<Cell, List<Cell>> alternatives) {
        var rolls = source.split();
        var drafts = towns.stream().map(t -> t.draw(rolls)).toList();
        var garrisons = new Garrisons(drafts, source.split());
        long tie = source.nextLong();
        var fixed = new Flights(drafts, source.split()).assign(alternatives);
        long rolled = drafts.stream().filter(d -> d.drawn().contains(TYPES.elephant())).count();
        var variants = new ArrayList<Variant>();
        for (int total = rolled >= 2 ? 2 : 1; total > 0 && variants.isEmpty(); total--) {
            for (int i = 0; i <= total; i++) {
                int starts = i;
                var lists = new Production(drafts, fixed, total, starts, new SplittableRandom(tie));
                lists.solve().ifPresent(result -> variants.add(garrisons.assign(starts, result)));
            }
        }
        return List.copyOf(variants);
    }
}
