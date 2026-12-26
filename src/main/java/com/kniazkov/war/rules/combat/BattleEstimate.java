package com.kniazkov.war.rules.combat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/**
 * Свёртка распределения исходов штурма или полевого боя к средним потерям.
 * @param victory вероятность выбытия всей защиты
 * @param loss ожидаемая цена потерь в атаке
 * @param damage ожидаемая цена потерь в обороне
 */
public record BattleEstimate(BigDecimal victory, BigDecimal loss, BigDecimal damage) {
    /**
     * Возвращает точные состояния продолжения одного законного боя, без использования источника случайности.
     * @param scenario известная позиция и конкретная атака
     * @return вероятности всех различных исходов с конкретными воинами
     */
    public static BattleDistribution distribute(BattleScenario scenario) {
        return new BattleSearch(scenario).calculate();
    }

    /**
     * Перебирает все 25 пар бросков в каждом достижимом поединке.
     * Каждая новая волна встречает только сохранившихся защитников. После победы следующих атак нет.
     * @param waves отряды в порядке атаки
     * @param defense исходные защитники
     * @return точные средние для заданных строев
     */
    public static BattleEstimate calculate(List<BattleLine> waves, BattleLine defense) {
        if (waves.isEmpty()) {
            throw new IllegalArgumentException("Для штурма нужен хотя бы один отряд");
        }
        int count = defense.powers().size();
        var mass = new BigDecimal[count + 1];
        Arrays.fill(mass, BigDecimal.ZERO);
        mass[0] = BigDecimal.ONE;
        var loss = BigDecimal.ZERO;
        for (var wave : waves) {
            var line = wave.powers();
            if (line.isEmpty() || line.size() > 8) {
                throw new IllegalArgumentException("В одной атаке участвует от одного до восьми воинов");
            }
            for (int i = 0; i < line.size(); i++) {
                AssaultOdds.fight(line.get(i), defense.powers(), mass);
                var defeated = BigDecimal.ONE.subtract(mass[count]);
                loss = loss.add(defeated.multiply(BigDecimal.valueOf(wave.cost(i))));
            }
        }
        var damage = BigDecimal.ZERO;
        int cost = 0;
        for (int i = 1; i <= count; i++) {
            cost += defense.cost(i - 1);
            damage = damage.add(mass[i].multiply(BigDecimal.valueOf(cost)));
        }
        return new BattleEstimate(mass[count], loss, damage);
    }
}
