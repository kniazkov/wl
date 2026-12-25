package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;

/** Сила очередного бойца до броска и цена его выбытия для прогноза на суше. */
public final class BattleLine {
    private final List<Integer> powers;
    private final List<Integer> costs;

    private BattleLine(List<Integer> powers, List<Integer> costs) {
        this.powers = List.copyOf(powers);
        this.costs = List.copyOf(costs);
    }

    /**
     * Собственный отряд с благословениями и бонусами. Поддержка пересчитывается после каждой потери.
     * @param units участники, в том числе прибывающие подкрепления
     * @param walls укрепления при обороне города, пустое значение в поле и при атаке
     * @return боевой строй
     */
    public static BattleLine own(List<Unit> units, OptionalInt walls) {
        var order = Duel.INSTANCE.groundOrder().thenComparing(StackOrder.INSTANCE);
        var line = units.stream().sorted(order).toList();
        var powers = new ArrayList<Integer>(line.size());
        for (int i = 0; i < line.size(); i++) {
            powers.add(Duel.INSTANCE.rating(line.subList(i, line.size()), walls));
        }
        return new BattleLine(powers, line.stream().map(BattleLine::cost).toList());
    }

    /**
     * Соединяет две последовательные обороны для прогноза похода с промежуточным боем.
     * Рейтинги рассчитаны отдельно. Гарнизон не поддерживает полевой заслон.
     * @param next противник, которого встретят уцелевшие после первого боя
     * @return защитники в порядке встреч
     */
    public BattleLine followedBy(BattleLine next) {
        var ratings = new ArrayList<>(powers);
        ratings.addAll(next.powers);
        var prices = new ArrayList<>(costs);
        prices.addAll(next.costs);
        return new BattleLine(ratings, prices);
    }

    private static int cost(Unit unit) {
        if (unit.bonuses().contains(Bonus.INVULNERABILITY)) {
            return Bonus.INVULNERABILITY.value();
        }
        return unit.strength() + unit.bonusValue() + (unit.type().canCarryBonuses() ? 2 : 0);
    }

    /**
     * Оценка по открытым типам. Скрытые благословения и бонусы соперника неизвестны.
     * @param types видимые участники боя
     * @param walls уровень видимых стен, ноль в поле и при атаке
     * @return строй при базовой силе участников
     */
    public static BattleLine visible(List<UnitType> types, int walls) {
        var line = types.stream().sorted(Comparator.comparingInt(UnitType::battleOrder)).toList();
        var powers = AssaultOdds.powers(line.stream().map(UnitType::strength).toList(), walls);
        var costs = line.stream().map(type -> type.strength() + (type.canCarryBonuses() ? 2 : 0)).toList();
        return new BattleLine(powers, costs);
    }

    /** {@return суммарная цена выбытия всех участников строя} */
    public int value() {
        return costs.stream().mapToInt(Integer::intValue).sum();
    }

    List<Integer> powers() {
        return powers;
    }

    int cost(int i) {
        return costs.get(i);
    }
}
