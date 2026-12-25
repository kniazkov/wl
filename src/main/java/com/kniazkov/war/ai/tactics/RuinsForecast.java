package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.RewardLimits;
import com.kniazkov.war.core.ruins.RuinsDistribution;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.core.view.library.RuinsEntry;
import com.kniazkov.war.rules.combat.Duel;
import java.util.List;

/**
 * Прогноз одной попытки с учётом риска проиграть поединок.
 * @param victory вероятность успеха
 * @param goldChance вероятность получить золото
 * @param gold ожидаемая сумма золота
 * @param spoils ожидаемая ценность предметов и пополнения
 * @param wages ожидаемое жалование новых воинов
 */
public record RuinsForecast(double victory, double goldChance, double gold, double spoils, double wages) {
    private static final RuinsForecast ZERO = new RuinsForecast(0, 0, 0, 0, 0);

    /**
     * Оценивает попытку по сведениям наблюдателя.
     * @param knight рыцарь, который войдёт в руины
     * @param group весь отряд, включая рыцаря
     * @param info доступная запись об этих руинах
     * @param sites число охраняемых руин
     * @return шансы и ожидаемая награда
     */
    public static RuinsForecast estimate(Unit knight, List<Unit> group, RuinsInspectionView info, int sites) {
        if (info instanceof RuinsInspectionView.Known(var entry)) {
            return known(entry).times(chance(knight, group, entry.guard()));
        }
        if (info != RuinsInspectionView.UNKNOWN) {
            return ZERO;
        }
        int share = RuinsDistribution.share(sites);
        int rare = Math.min(sites, RuinsDistribution.SPECIAL);
        int allies = sites - rare - 2 * share;
        var special = bonus(Bonus.FLIGHT).plus(bonus(Bonus.MOVEMENT)).times(0.5);
        var result = special.times(rare * chance(knight, group, UnitCatalog.V1.dragon()));
        for (var guard : RuinsDistribution.GUARDS) {
            double weight = share * chance(knight, group, guard) / RuinsDistribution.GUARDS.size();
            result = result.plus(ordinary(guard).times(weight));
        }
        for (var guard : RuinsDistribution.ALLIES) {
            double count = (1 + RewardLimits.forGuard(guard).maximumUnits()) / 2.0;
            double weight = allies * chance(knight, group, guard) / RuinsDistribution.ALLIES.size();
            result = result.plus(reinforcements(guard, count).times(weight));
        }
        return result.times(1.0 / sites);
    }

    private static double chance(Unit knight, List<Unit> group, UnitType guard) {
        return Duel.INSTANCE.successfulRolls(knight, group, guard.strength()) / 5.0;
    }

    private static RuinsForecast known(RuinsEntry entry) {
        return switch (entry.reward()) {
            case GoldReward money -> money(money.amount());
            case BonusReward item -> bonus(item.bonus());
            case UnitsReward troops -> reinforcements(troops.type(), troops.count());
        };
    }

    private static RuinsForecast ordinary(UnitType guard) {
        var limits = RewardLimits.forGuard(guard);
        var cash = money((limits.minimumGold() + limits.maximumGold()) / 2.0);
        double value = limits.bonuses().stream().filter(item -> item != Bonus.FLIGHT && item != Bonus.MOVEMENT)
                .mapToDouble(item -> bonus(item).spoils()).average().orElseThrow();
        return cash.plus(new RuinsForecast(1, 0, 0, value, 0));
    }

    private static RuinsForecast money(double amount) {
        return new RuinsForecast(1, 1, amount, 0, 0);
    }

    static RuinsForecast bonus(Bonus item) {
        return new RuinsForecast(1, 0, 0, 4 + 2 * item.value(), 0);
    }

    private static RuinsForecast reinforcements(UnitType type, double count) {
        return new RuinsForecast(1, 0, 0, count * type.strength(), count * type.salary());
    }

    private RuinsForecast plus(RuinsForecast other) {
        return new RuinsForecast(victory + other.victory, goldChance + other.goldChance, gold + other.gold,
                spoils + other.spoils, wages + other.wages);
    }

    private RuinsForecast times(double factor) {
        return new RuinsForecast(victory * factor, goldChance * factor, gold * factor,
                spoils * factor, wages * factor);
    }
}
