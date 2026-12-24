package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.RewardLimits;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** Один равномерный розыгрыш клеток руин без возвращения и отдельный выбор содержимого. */
final class Rewards {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final List<UnitType> GUARDS = List.of(TYPES.wizard(), TYPES.devil(), TYPES.demon(), TYPES.dragon());
    private final RandomGenerator random;

    Rewards(RandomGenerator random) {
        this.random = random;
    }

    Map<Cell, RuinsSpec> draw(List<MapObject> ruins) {
        var sites = new ArrayList<>(ruins);
        Collections.shuffle(sites, random);
        var result = new HashMap<Cell, RuinsSpec>();
        result.put(sites.get(0).origin(), new RuinsSpec(TYPES.dragon(), new BonusReward(Bonus.FLIGHT)));
        result.put(sites.get(1).origin(), new RuinsSpec(TYPES.dragon(), new BonusReward(Bonus.MOVEMENT)));
        int third = (sites.size() - 2) / 3;
        int shields = 0;
        for (int i = 2; i < sites.size(); i++) {
            RuinsSpec spec;
            if (i < 2 + third) {
                spec = gold(guard());
            } else if (i < 2 + 2 * third) {
                spec = artifact(guard(), shields);
                if (spec.reward() instanceof BonusReward(var bonus) && bonus == Bonus.INVULNERABILITY) {
                    shields++;
                }
            } else {
                spec = allies();
            }
            result.put(sites.get(i).origin(), spec);
        }
        return Map.copyOf(result);
    }

    private UnitType guard() {
        int roll = random.nextInt(10);
        if (roll < 4) {
            return TYPES.wizard();
        }
        if (roll < 7) {
            return TYPES.devil();
        }
        return roll < 9 ? TYPES.demon() : TYPES.dragon();
    }

    private RuinsSpec gold(UnitType guard) {
        var limits = RewardLimits.forGuard(guard);
        int amount = random.nextInt(limits.minimumGold(), limits.maximumGold() + 1);
        return new RuinsSpec(guard, new GoldReward(amount));
    }

    private RuinsSpec artifact(UnitType guard, int shields) {
        var bonuses = RewardLimits.forGuard(guard).bonuses().stream()
                .filter(b -> b != Bonus.FLIGHT && b != Bonus.MOVEMENT)
                .filter(b -> shields < 8 || b != Bonus.INVULNERABILITY).sorted().toList();
        return new RuinsSpec(guard, new BonusReward(bonuses.get(random.nextInt(bonuses.size()))));
    }

    private RuinsSpec allies() {
        UnitType type = GUARDS.get(random.nextInt(GUARDS.size()));
        int count = random.nextInt(1, RewardLimits.forGuard(type).maximumUnits() + 1);
        return new RuinsSpec(type, new UnitsReward(type, count));
    }
}
