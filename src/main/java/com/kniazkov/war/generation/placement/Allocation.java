package com.kniazkov.war.generation.placement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

/** Целочисленное распределение замков и предварительных стартовых мест без привязки цветов. */
final class Allocation {
    private final RandomGenerator random;

    Allocation(RandomGenerator random) {
        this.random = random;
    }

    // На архипелаге сначала заселяем каждый выбранный остров. На континентах делим всё по площади.
    int[] castles(List<Integer> areas, int count, boolean archipelago) {
        int total = areas.stream().mapToInt(Integer::intValue).sum();
        int[] result = new int[areas.size()];
        int[] remainders = new int[areas.size()];
        int base = archipelago ? 1 : 0;
        int free = count - base * areas.size();
        int left = count;
        for (int i = 0; i < areas.size(); i++) {
            int product = free * areas.get(i);
            result[i] = base + product / total;
            remainders[i] = product % total;
            left -= result[i];
        }
        var order = shuffled(areas.size());
        order.sort(Comparator.comparingInt((Integer i) -> remainders[i]).reversed());
        for (int i = 0; i < left; i++) {
            result[order.get(i)]++;
        }
        return result;
    }

    int[] starts(int[] castles, int players, boolean archipelago) {
        int total = IntStream.of(castles).sum();
        var selected = shuffled(castles.length);
        if (archipelago) {
            selected.sort(Comparator.comparingInt((Integer i) -> castles[i]).reversed());
            selected = selected.subList(0, Math.min(players, selected.size()));
        } else {
            selected.removeIf(i -> 2 * players * castles[i] < total);
            if (selected.size() > players) {
                selected = closest(selected, castles, players);
            }
        }
        int[] result = new int[castles.length];
        int sum = 0;
        for (int i : selected) {
            result[i] = 1;
            sum += castles[i];
        }
        for (int n = selected.size(); n < players; n++) {
            Collections.shuffle(selected, random);
            int chosen = largestDeficit(selected, castles, result, sum, players);
            if (chosen < 0) {
                return new int[0];
            }
            result[chosen]++;
        }
        return result;
    }

    // Внутри одного острова начинаем с самых населённых районов. Нулевые квоты пропускаем.
    int[] districtStarts(int[] castles, int players) {
        var order = shuffled(castles.length);
        int sum = IntStream.of(castles).sum();
        int[] seats = new int[castles.length];
        for (int i = 0; i < players; i++) {
            int next = largestDeficit(order, castles, seats, sum, players);
            seats[next]++;
        }
        return seats;
    }

    // Не более четырёх континентов. Перебираем все подмножества нужной мощности.
    private List<Integer> closest(List<Integer> eligible, int[] castles, int players) {
        var variants = new ArrayList<List<Integer>>();
        int best = Integer.MAX_VALUE;
        for (int mask = 1; mask < 1 << eligible.size(); mask++) {
            if (Integer.bitCount(mask) != players) {
                continue;
            }
            var group = new ArrayList<Integer>();
            for (int i = 0; i < eligible.size(); i++) {
                if ((mask & 1 << i) != 0) {
                    group.add(eligible.get(i));
                }
            }
            var range = group.stream().mapToInt(i -> castles[i]).summaryStatistics();
            int spread = range.getMax() - range.getMin();
            if (spread < best) {
                variants.clear();
                best = spread;
            }
            if (spread == best) {
                variants.add(group);
            }
        }
        return variants.get(random.nextInt(variants.size()));
    }

    private int largestDeficit(List<Integer> selected, int[] castles, int[] starts, int sum, int players) {
        int chosen = -1;
        int largest = Integer.MIN_VALUE;
        for (int i : selected) {
            int deficit = players * castles[i] - starts[i] * sum;
            if (starts[i] < castles[i] && deficit > largest) {
                chosen = i;
                largest = deficit;
            }
        }
        return chosen;
    }

    private List<Integer> shuffled(int count) {
        var order = new ArrayList<>(IntStream.range(0, count).boxed().toList());
        Collections.shuffle(order, random);
        return order;
    }
}
