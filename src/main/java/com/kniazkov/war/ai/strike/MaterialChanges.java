package com.kniazkov.war.ai.strike;

import com.kniazkov.war.ai.assets.AssetValue;
import com.kniazkov.war.ai.projection.PresumedCastle;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Непосредственное изменение активов P33, без повторного начисления за маршрут и без скидки P08. */
public final class MaterialChanges {
    private MaterialChanges() {
    }

    /**
     * Сравнивает условные позиции одного хода до вычитания общей базы P14.
     * Неизвестная казна или заказ не превращаются в известный нулевой баланс.
     * @param before исходная позиция
     * @param after непосредственный исход
     * @return изменения исходных действующих цветов
     */
    public static Map<Side, Double> between(PresumedPosition before, PresumedPosition after) {
        var first = total(before);
        var next = total(after);
        var result = new EnumMap<Side, Double>(Side.class);
        for (var side : before.active()) {
            var change = next.getOrDefault(side, 0.0) - first.getOrDefault(side, 0.0);
            if (change != 0) {
                result.put(side, change);
            }
        }
        // Целое перемещение не имеет материальной стоимости, поэтому отдельно его не начисляем.
        return Map.copyOf(result);
    }

    private static Map<Side, Double> total(PresumedPosition position) {
        var result = new EnumMap<Side, Double>(Side.class);
        position.roster().stacks().values().stream().flatMap(List::stream)
                .map(fighter -> fighter.model()).sorted(java.util.Comparator.comparing(unit -> unit.id()))
                .filter(unit -> unit.owner() instanceof Side).forEach(unit -> result.merge((Side) unit.owner(),
                        (double) unit.strength() + AssetValue.knight(unit.type(), unit.bonusValue()), Double::sum));
        position.castles().keySet().stream().sorted(Cell.ROW_ORDER).map(position.castles()::get)
                .filter(town -> town.owner() instanceof Side)
                .forEach(town -> result.merge((Side) town.owner(), castle(town), Double::sum));
        return result;
    }

    private static double castle(PresumedCastle town) {
        return AssetValue.castle(town.estimatedTax(), town.walls(), town.products())
                + town.order().flatMap(order -> order).map(AssetValue::progress).orElse(0.0);
    }
}
