package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.Unit;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;
import java.util.random.RandomGenerator;

/** Сравнение в пятидесятых долях единицы без округления дробной поддержки и защиты. */
public enum Duel {
    /** Общие правила одного поединка. */
    INSTANCE;

    private static final int SCALE = 50;

    /**
     * Сравнивает двух бойцов после двух независимых бросков.
     * @param attackers оставшиеся участники атаки в боевом порядке
     * @param defenders оставшаяся очередь защиты
     * @param fortification уровень укреплений, в поле отсутствует
     * @param random поток боя
     * @return победил ли первый атакующий своего противника
     */
    public boolean wins(List<Unit> attackers, List<Unit> defenders, OptionalInt fortification, RandomGenerator random) {
        int attack = rating(attackers, OptionalInt.empty()) + random.nextInt(5) * SCALE;
        return attack > rating(defenders, fortification) + random.nextInt(5) * SCALE;
    }

    /** {@return порядок выхода на суше внутри уже отсортированного стека} */
    public Comparator<Unit> groundOrder() {
        return Comparator.comparingInt(this::priority);
    }

    private int priority(Unit unit) {
        if (!unit.type().canJoinGarrison()) {
            return 2;
        }
        return unit.bonuses().contains(Bonus.INVULNERABILITY) ? 1 : 0;
    }

    int rating(List<Unit> line, OptionalInt walls) {
        int fort = walls.isPresent() ? walls.getAsInt()
                + line.stream().flatMap(unit -> unit.bonuses().stream()).mapToInt(this::defense).sum() : 0;
        return power(line.getFirst().strength() + command(line), support(line), fort);
    }

    /**
     * Сравнивает рыцаря с защитником руин с учётом личных бонусов.
     * @param knight выбранный по порядку строя рыцарь
     * @param group весь выделенный отряд
     * @param guard базовая сила защитника
     * @param random поток боя
     * @return победа над стражем без встречного броска
     */
    public boolean explores(Unit knight, List<Unit> group, int guard, RandomGenerator random) {
        return exploration(knight, group) + random.nextInt(5) * SCALE > guard * SCALE;
    }

    /**
     * Перебирает пять возможных бросков рыцаря без расходования случайных чисел.
     * @param knight последний рыцарь в порядке стека
     * @param group весь выделенный отряд
     * @param guard базовая сила защитника
     * @return число побед из пяти
     */
    public int successfulRolls(Unit knight, List<Unit> group, int guard) {
        int base = exploration(knight, group);
        int wins = 0;
        for (int roll = 0; roll < 5; roll++) {
            if (base + roll * SCALE > guard * SCALE) {
                wins++;
            }
        }
        return wins;
    }

    private int exploration(Unit knight, List<Unit> group) {
        int support = group.stream().mapToInt(Unit::strength).sum() - knight.strength();
        return power(knight.strength() + command(List.of(knight)), support, 0);
    }

    static int power(int strength, int support, int defense) {
        return Math.min(17 * SCALE, (5 * strength + support) * (10 + defense));
    }

    static int victories(int attacker, int defender) {
        int count = 0;
        for (int left = 0; left < 5; left++) {
            for (int right = 0; right < 5; right++) {
                if (attacker + left * SCALE > defender + right * SCALE) {
                    count++;
                }
            }
        }
        return count;
    }

    private int support(List<Unit> line) {
        return line.stream().skip(1).limit(7).mapToInt(Unit::strength).sum();
    }

    private int command(List<Unit> line) {
        return line.stream().flatMap(unit -> unit.bonuses().stream()).mapToInt(bonus -> switch (bonus) {
            case COMMAND_1, COMMAND_2, COMMAND_3, COMMAND_4 -> bonus.value();
            default -> 0;
        }).sum();
    }

    private int defense(Bonus bonus) {
        return switch (bonus) {
            case DEFENSE_1, DEFENSE_2, DEFENSE_3, DEFENSE_4, DEFENSE_5 -> bonus.value();
            default -> 0;
        };
    }
}
