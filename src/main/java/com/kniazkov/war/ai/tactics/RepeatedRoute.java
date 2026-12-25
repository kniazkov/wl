package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.MarchStage.Leg;
import java.util.List;
import java.util.Optional;

/** Два подряд одинаковых круга по местам разворота без достижения цели. */
final class RepeatedRoute {
    private RepeatedRoute() {
    }

    /** Возвращает цель выхода на третий круг. Перед первым кругом допускается произвольный путь. */
    static Optional<Cell> departure(List<Leg> legs, Cell here) {
        if (legs.size() < 4) {
            return Optional.empty();
        }
        int count = legs.size() + 1;
        int[] prefix = new int[count];
        int left = 0;
        int right = 0;
        // Z-функция на обратной последовательности пунктов, начиная с текущей клетки.
        for (int d = 1; 2 * d < count; d++) {
            int same = d < right ? Math.min(right - d, prefix[d - left]) : 0;
            while (d + same < count && point(legs, here, same).equals(point(legs, here, d + same))) {
                same++;
            }
            if (d >= 2 && same > d) {
                return Optional.of(legs.get(legs.size() - d).target());
            }
            prefix[d] = same;
            if (right < d + same) {
                left = d;
                right = d + same;
            }
        }
        return Optional.empty();
    }

    private static Cell point(List<Leg> legs, Cell here, int index) {
        return index == 0 ? here : legs.get(legs.size() - index).origin();
    }
}
