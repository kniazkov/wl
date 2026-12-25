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
record Objective(Cell cell, Owner owner, List<UnitType> units, BattleLine defense, double gain) {
    Objective {
        units = List.copyOf(units);
    }

    static Objective field(StackInspectionView stack) {
        return new Objective(stack.cell(), stack.owner(), stack.types(), BattleLine.visible(stack.types(), 0), 0);
    }

    static Objective castle(CastleInspectionView town) {
        var line = BattleLine.visible(town.garrison(), town.fortification());
        double value = value(town.knownTax().orElse(35), town.fortification(), town.products());
        double acquired = value - (town.fortification() == 0 ? 0 : 0.5);
        double loss = town.owner() == Owner.NEUTRAL ? 0 : value;
        return new Objective(town.castle(), town.owner(), town.garrison(), line, acquired + loss);
    }

    double gain(BattleEstimate battle, double relief) {
        double value = battle.victory().doubleValue() * (gain + relief) - battle.loss().doubleValue();
        return owner == Owner.NEUTRAL ? value : value + battle.damage().doubleValue();
    }

    static double transfer(OwnCastleView town) {
        double value = value(town.tax(), town.fortification(), town.products());
        return 2 * value - (town.fortification() == 0 ? 0 : 0.5);
    }

    private static double value(int tax, int walls, List<UnitType> products) {
        double production = products.stream().filter(type -> type.productionTime().isPresent())
                .mapToDouble(type -> (double) type.strength() / type.productionTime().getAsInt()).max().orElse(0);
        return 6 + tax / 35.0 + walls / 2.0 + production;
    }
}
