package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.content.ContentResult.Castle;
import com.kniazkov.war.generation.content.ContentResult.Variant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

/** Налоги, стены, артефакты и жребий каждого типа гарнизона одинаковы во всех вариантах одной попытки. */
final class Garrisons {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final List<Bonus> BONUSES = List.of(Bonus.COMMAND_1, Bonus.COMMAND_2,
            Bonus.DEFENSE_1, Bonus.DEFENSE_2, Bonus.DEFENSE_3);
    private static final List<Integer> WALLS = List.of(1, 2, 2, 3, 3, 3, 3, 4, 4, 5);

    private record Roll(Town town, int tax, int walls, Optional<Bonus> bonus, List<Integer> numbers) {
    }

    private final List<Roll> rolls = new ArrayList<>();

    Garrisons(List<Draft> drafts, RandomGenerator random) {
        var artifacts = artifacts(drafts, random);
        for (var draft : drafts) {
            var town = draft.town();
            int walls = town.start() ? 1 : WALLS.get(random.nextInt(WALLS.size()));
            var bonus = Optional.ofNullable(artifacts.get(town.cell()));
            var numbers = IntStream.range(0, 12).map(i -> random.nextInt(10)).boxed().toList();
            rolls.add(new Roll(town, random.nextInt(30, 41), walls, bonus, numbers));
        }
    }

    Variant assign(int atStart, Map<Cell, List<UnitType>> lists) {
        var castles = new HashMap<Cell, Castle>();
        for (var roll : rolls) {
            var cell = roll.town().cell();
            var products = new ArrayList<>(lists.get(cell));
            if (roll.town().port()) {
                products.add(TYPES.ship());
            }
            var spec = new CastleSpec(roll.tax(), products, roll.bonus());
            var members = roll.town().start() ? List.of(TYPES.knight(), spec.startingCompanion())
                    : defenders(roll, spec);
            castles.put(cell, new Castle(spec, roll.walls(), members));
        }
        return new Variant(atStart, castles);
    }

    private Map<Cell, Bonus> artifacts(List<Draft> drafts, RandomGenerator random) {
        var sites = new ArrayList<Cell>();
        for (var draft : drafts) {
            if (!draft.town().start()) {
                sites.add(draft.town().cell());
            }
        }
        Collections.shuffle(sites, random);
        var artifacts = new HashMap<Cell, Bonus>();
        for (int i = 0; i < (sites.size() + 2) / 4; i++) {
            artifacts.put(sites.get(i), BONUSES.get(random.nextInt(BONUSES.size())));
        }
        return artifacts;
    }

    private List<UnitType> defenders(Roll roll, CastleSpec spec) {
        int value = spec.products().stream().mapToInt(type -> type == TYPES.ship() ? 1 : type.strength()).sum();
        var members = new ArrayList<UnitType>();
        for (var type : spec.products()) {
            if (type.canJoinGarrison()) {
                int count = quantity(value, roll.numbers().get(type.battleOrder() - 1));
                members.addAll(Collections.nCopies(count, type));
            }
        }
        return members;
    }

    static int quantity(int value, int roll) {
        if (value <= 5) {
            return roll < 6 ? 1 : roll < 9 ? 2 : 3;
        }
        if (value <= 7) {
            return roll < 4 ? 1 : roll < 8 ? 2 : 3;
        }
        return roll < 2 ? 1 : roll < 6 ? 2 : 3;
    }
}
