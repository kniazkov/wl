package com.kniazkov.war.generation.placement;

import com.kniazkov.war.generation.placement.CastleSites.District;
import com.kniazkov.war.generation.placement.CastleSites.Island;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Делит уже назначенные острову замки и старты между районами по площади проходимой суши. */
final class Districts {
    record Share(District district, int castles, int starts, int ports) {
    }

    private final Allocation allocation;
    private final int sea;
    private final boolean separate;

    Districts(Allocation allocation, int sea, boolean separate) {
        this.allocation = allocation;
        this.sea = sea;
        this.separate = separate;
    }

    List<Share> divide(Island island, int count, int players) {
        var districts = island.districts().stream()
                .sorted(Comparator.comparingInt(District::area).reversed()).toList();
        if (count == 0) {
            return List.of();
        }
        if (allInLargest(districts, count)) {
            return List.of(single(districts.getFirst(), count, players));
        }
        int[] quotas = allocation.castles(districts.stream().map(District::area).toList(), count, false);
        if (separate) {
            reserveCoast(districts, quotas);
        }
        var starts = allocation.districtStarts(quotas, players);
        List<Share> result = new ArrayList<>();
        for (int i = 0; i < quotas.length; i++) {
            if (quotas[i] > 0) {
                District district = districts.get(i);
                result.add(new Share(district, quotas[i], starts[i], district.coastal(sea) ? 1 : 0));
            }
        }
        return result.size() == 1 ? List.of(single(result.getFirst().district(), count, players)) : result;
    }

    // Если всем остальным вместе полагается меньше половины замка, наибольший остаток
    // у первого района. Без лишней жеребьёвки прежняя последовательность выбора мест сохранится.
    private boolean allInLargest(List<District> districts, int count) {
        District largest = districts.getFirst();
        int area = districts.stream().mapToInt(District::area).sum();
        return 2 * count * (area - largest.area()) < area && (!separate || largest.coastal(sea));
    }

    private Share single(District district, int count, int players) {
        int ports = district.coastal(sea) ? Math.min(count, separate ? 1 : 2) : 0;
        return new Share(district, count, players, ports);
    }

    // На нескольких островах сохраняем хотя бы один замок у общего водоёма на каждом острове.
    private void reserveCoast(List<District> districts, int[] quotas) {
        int coast = -1;
        int donor = 0;
        for (int i = 0; i < districts.size(); i++) {
            if (districts.get(i).coastal(sea)) {
                if (quotas[i] > 0) {
                    return;
                }
                if (coast < 0) {
                    coast = i;
                }
            }
            if (quotas[i] > quotas[donor]) {
                donor = i;
            }
        }
        if (coast >= 0) {
            quotas[donor]--;
            quotas[coast]++;
        }
    }
}
