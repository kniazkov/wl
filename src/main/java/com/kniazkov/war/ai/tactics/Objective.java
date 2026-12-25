package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.CastleInspectionView;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.core.view.StackInspectionView;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import java.util.List;

/** Видимая цель и изменение стоимости владений при её захвате. */
record Objective(Cell cell, Owner owner, List<UnitType> units, BattleLine defense, double gain, double victory) {
    Objective {
        units = List.copyOf(units);
    }

    static Objective field(StackInspectionView stack) {
        return new Objective(stack.cell(), stack.owner(), stack.types(), BattleLine.visible(stack.types(), 0), 0, 0);
    }

    static Objective castle(CastleInspectionView town) {
        var line = BattleLine.visible(town.garrison(), town.fortification());
        double value = value(town.knownTax().orElse(35), town.fortification(), town.products());
        double acquired = value - (town.fortification() == 0 ? 0 : 0.5);
        double loss = town.owner() == Owner.NEUTRAL ? 0 : value;
        return new Objective(town.castle(), town.owner(), town.garrison(), line, acquired + loss, 0);
    }

    /** Проверяет возможность более сильной защиты, когда в гарнизоне виден рыцарь. */
    Objective reinforced(int walls) {
        return new Objective(cell, owner, units, BattleLine.visible(units, walls), gain, victory);
    }

    Objective decisive(double outcome) {
        return new Objective(cell, owner, units, defense, gain, outcome);
    }

    double gain(BattleEstimate battle, double relief, List<BattleLine> waves) {
        double chance = battle.victory().doubleValue();
        if (victory > 0) {
            // При взятии последнего замка партия окончена. Материальные потери важны только при неудаче.
            double damage = battle.damage().doubleValue() - chance * defense.value();
            int loss = waves.stream().mapToInt(BattleLine::value).sum();
            return chance * victory + damage - (1 - chance) * loss;
        }
        double value = chance * (gain + relief) - battle.loss().doubleValue();
        return owner == Owner.NEUTRAL ? value : value + battle.damage().doubleValue();
    }

    static double holding(OwnCastleView town) {
        return value(town.tax(), town.fortification(), town.products());
    }

    static double transfer(OwnCastleView town) {
        return transfer(town, town.fortification());
    }

    static double transfer(OwnCastleView town, int walls) {
        double value = value(town.tax(), walls, town.products());
        return 2 * value - (walls == 0 ? 0 : 0.5);
    }

    private static double value(int tax, int walls, List<UnitType> products) {
        double production = products.stream().filter(type -> type.productionTime().isPresent())
                .mapToDouble(type -> (double) type.strength() / type.productionTime().getAsInt()).max().orElse(0);
        return 6 + tax / 35.0 + walls / 2.0 + production;
    }
}
