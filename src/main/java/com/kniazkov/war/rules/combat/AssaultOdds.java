package com.kniazkov.war.rules.combat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Точный расчёт штурма без артефактов. Силы передаются в боевом порядке, с учётом
 * благословений. При штурме нейтрального замка единственный рыцарь сражается последним.
 */
public final class AssaultOdds {
    private static final BigDecimal PAIR = new BigDecimal("0.04");
    private final List<Integer> defense;

    /**
     * Готовит силу каждого защитника после потери всех стоящих перед ним.
     * @param defenders начальные силы гарнизона в порядке боя
     * @param walls уровень укреплений
     */
    public AssaultOdds(List<Integer> defenders, int walls) {
        defense = powers(defenders, walls);
    }

    /**
     * Считает вероятность первого захвата за всю серию. После победы атаки прекращаются.
     * @param waves волны в порядке атаки, в каждой силы от одного до восьми воинов
     * @return вероятность от нуля до единицы без округления
     */
    public BigDecimal capture(List<List<Integer>> waves) {
        // Ячейка i содержит массу исходов с i убитыми защитниками. Последняя ячейка поглощающая.
        var mass = new BigDecimal[defense.size() + 1];
        Arrays.fill(mass, BigDecimal.ZERO);
        mass[0] = BigDecimal.ONE;
        for (var wave : waves) {
            if (wave.isEmpty() || wave.size() > 8) {
                throw new IllegalArgumentException("В одной атаке участвует от одного до восьми воинов");
            }
            for (int power : powers(wave, 0)) {
                fight(power, defense, mass);
            }
        }
        return mass[defense.size()];
    }

    // Победивший атакующий сразу встречает следующего защитника. Проигравший передаёт бой следующему.
    static void fight(int power, List<Integer> defense, BigDecimal[] mass) {
        for (int i = 0; i < defense.size(); i++) {
            if (mass[i].signum() != 0) {
                int victories = Duel.victories(power, defense.get(i));
                var won = mass[i].multiply(PAIR).multiply(BigDecimal.valueOf(victories));
                mass[i] = mass[i].subtract(won);
                mass[i + 1] = mass[i + 1].add(won);
            }
        }
    }

    static List<Integer> powers(List<Integer> line, int walls) {
        var result = new ArrayList<Integer>(line.size());
        for (int i = 0; i < line.size(); i++) {
            int support = 0;
            for (int j = i + 1; j < Math.min(line.size(), i + 8); j++) {
                support += line.get(j);
            }
            result.add(Duel.power(line.get(i), support, walls));
        }
        return List.copyOf(result);
    }
}
