package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.TerrainShares.Group;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Целочисленные площади до размещения объектов. Внутренние пропорции служат ориентирами.
 * @param plains равнины
 * @param wet вода и болота
 * @param highlands горы и холмы
 * @param forests лес
 */
public record TerrainBudget(int plains, int wet, int highlands, int forests) {
    /**
     * Распределяет оставшиеся после деления клетки по убыванию остатка.
     * Равные остатки сохраняют порядок регуляторов.
     * @param map параметры карты
     * @return точные числа клеток в четырёх группах
     */
    public static TerrainBudget calculate(MapOptions map) {
        Group[] order = Group.values();
        int[] counts = new int[order.length];
        int[] remainders = new int[order.length];
        int area = map.size().area();
        int left = area;
        for (Group group : order) {
            int product = area * map.shares().share(group);
            counts[group.ordinal()] = product / 100;
            remainders[group.ordinal()] = product % 100;
            left -= product / 100;
        }
        Arrays.sort(order, Comparator.comparingInt(group -> -remainders[group.ordinal()]));
        for (int index = 0; index < left; index++) {
            counts[order[index].ordinal()]++;
        }
        return new TerrainBudget(counts[0], counts[1], counts[2], counts[3]);
    }

    /** {@return желательное число клеток болота на берегах} */
    public int swamps() {
        return (wet + 8) / 16;
    }

    /** {@return желательное число клеток холмов у гор} */
    public int hills() {
        return (2 * highlands + 2) / 5;
    }

    /** {@return резерв открытой воды для новых клеток русел} */
    public int rivers() {
        int area = plains + wet + highlands + forests;
        return Math.min((wet - swamps() + 4) / 8, area / 64);
    }
}
