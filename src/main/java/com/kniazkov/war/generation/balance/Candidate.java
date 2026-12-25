package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.generation.balance.BalanceResult.Selected;
import com.kniazkov.war.generation.balance.BalanceResult.Siege;
import com.kniazkov.war.generation.balance.BalanceResult.Timing;
import com.kniazkov.war.generation.content.ContentResult.Ready;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** Одна проверенная расстановка до жеребьёвки. Порядок задают номер попытки и индекс варианта. */
record Candidate(int number, Ready content, int variant, Ranking ranking,
                 List<Map<Cell, Timing>> targets, List<List<Siege>> exits) {
    Selected choose(int attempts, RandomGenerator random) {
        var colors = ranking.initiative.colors(content.game().sides(), random);
        var starts = content.roads().placement().starts();
        return new Selected(attempts, number, content, variant, colors, ranking.report(starts, targets, exits, colors));
    }

    boolean same(Candidate other) {
        return content.variants().get(variant).equals(other.content.variants().get(other.variant))
                && content.ruins().equals(other.content.ruins())
                && new HashSet<>(content.roads().placement().starts())
                .equals(new HashSet<>(other.content.roads().placement().starts()))
                && sameMap(content.roads().map(), other.content.roads().map());
    }

    private boolean sameMap(WorldMap first, WorldMap second) {
        for (Type type : Type.values()) {
            if (!first.objects(type).equals(second.objects(type))) {
                return false;
            }
        }
        for (var castle : first.objects(Type.CASTLE)) {
            if (!first.shipExits(castle.origin()).equals(second.shipExits(castle.origin()))) {
                return false;
            }
        }
        for (int y = 0; y < first.size(); y++) {
            for (int x = 0; x < first.size(); x++) {
                var cell = new Cell(x, y);
                if (first.terrain(cell) != second.terrain(cell) || first.hasRoad(cell) != second.hasRoad(cell)) {
                    return false;
                }
            }
        }
        return true;
    }
}
