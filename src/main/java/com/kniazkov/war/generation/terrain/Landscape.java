package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.generation.terrain.TerrainResult.Failure;
import com.kniazkov.war.generation.validation.Landmasses;
import java.util.List;
import java.util.random.RandomGenerator;

/** Последовательность построения одной карты. Временная сетка не разделяется между попытками. */
final class Landscape {
    private final TerrainPlan plan;
    private final Field field;

    Landscape(TerrainPlan plan, RandomGenerator random) {
        this.plan = plan;
        field = new Field(plan.game().map().size().length(), random);
    }

    TerrainResult build() {
        var options = plan.game().map();
        var budget = plan.budget();
        int shore = budget.wet() - budget.swamps() - budget.rivers();
        if (!new Coasts(field).grow(origins(), options.size().area() - shore)) {
            return Failure.COASTLINE;
        }

        var mountains = new Highlands(field);
        if (budget.highlands() > 0 && !mountains.grow(budget, options.shares().mountains())) {
            return Failure.HIGHLANDS;
        }
        if (budget.rivers() > 0) {
            int lostHills = new Rivers(field).carve(budget.rivers());
            if (lostHills < 0) {
                return Failure.COASTLINE;
            }
            if (!mountains.foothills(lostHills)) {
                return Failure.HIGHLANDS;
            }
        }
        return vegetation(mountains);
    }

    private TerrainResult vegetation(Highlands mountains) {
        var budget = plan.budget();
        var plants = new Vegetation(field);
        if (!plants.swamps(budget.swamps())) {
            return Failure.COASTLINE;
        }
        var passes = plants.forests(budget.forests(), plan.game().map().shares().forests());
        if (budget.highlands() > 0 && !mountains.finishPasses()) {
            return Failure.HIGHLANDS;
        }
        return validate(passes);
    }

    private TerrainResult validate(List<ForestPass> passes) {
        var map = field.snapshot();
        var land = new Landmasses(map);
        if (!land.matches(plan.geography(), plan.continents())) {
            return Failure.LANDMASSES;
        }
        if (plan.geography() == Geography.ARCHIPELAGO && !land.hasIslandSites()) {
            return Failure.ISLAND_SITES;
        }
        return new TerrainResult.Ready(map, land, ObjectCounts.calculate(plan.game().map(), land.land()), passes);
    }

    private int origins() {
        return switch (plan.geography()) {
            case MAINLAND -> 1;
            case CONTINENTS -> plan.continents();
            case ARCHIPELAGO -> field.random.nextInt(6, 11);
            case RANDOM -> throw new IllegalStateException("Нет выбранного типа карты");
        };
    }
}
