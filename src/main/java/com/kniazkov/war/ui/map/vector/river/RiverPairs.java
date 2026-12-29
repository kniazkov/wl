package com.kniazkov.war.ui.map.vector.river;

/** Устойчивое сопоставление поперечных соседей; арифметика не зависит от обхода течения. */
final class RiverPairs {
    private static final int MAX_SCORE = 16;

    private RiverPairs() {
    }

    static void match(RiverTopology graph, int[] groups) {
        // Оценки целочисленные и малы. Проходы по корзинам не требуют списка
        // объектов-кандидатов на карту и сохраняют фиксированный порядок равных.
        for (int score = MAX_SCORE; score > 0; score--) {
            for (int i = 0; i < groups.length; i++) {
                if (i % graph.geography().size() == 0) {
                    RiverCancellation.check();
                }
                if (groups[i] == i) {
                    match(graph, groups, i, 1, score);
                    match(graph, groups, i, 2, score);
                }
            }
        }
    }

    private static void match(RiverTopology graph, int[] groups, int a, int direction, int score) {
        if (groups[a] != a || !graph.connected(a, direction)) {
            return;
        }
        int b = graph.neighbor(a, direction);
        if (groups[b] == b && score(graph, a, b, direction) == score) {
            groups[a] = b;
            groups[b] = a;
        }
    }

    private static int score(RiverTopology graph, int a, int b, int along) {
        int first = (along + 1) % 4;
        int second = (along + 3) % 4;
        int support = parallel(graph, a, b, first) + parallel(graph, a, b, second);
        // Одиночная L-образная цепочка не образует общую продольную сторону.
        if (support == 0) {
            return shortExpansion(graph, a, b, first, second) || shortExpansion(graph, b, a, first, second)
                    ? 1 : 0;
        }
        int continuation = count(graph, a, first, second) + count(graph, b, first, second);
        int outside = (graph.connected(a, (along + 2) % 4) ? 2 : 0) + (graph.connected(b, along) ? 2 : 0);
        return Math.max(1, support + continuation - outside);
    }

    private static boolean shortExpansion(RiverTopology graph, int through, int side, int first, int second) {
        // Одноклеточное ответвление без продолжения рядом со сквозным
        // руслом неоднозначно: считаем его коротким расширением, а не
        // притоком. Длинный приток и простой поворот не объединяем.
        return graph.connected(through, first) && graph.connected(through, second)
                && Integer.bitCount(graph.flags(side) & 15) == 1 && (graph.flags(side) >>> 4) == 0;
    }

    private static int parallel(RiverTopology graph, int a, int b, int direction) {
        if (graph.connected(a, direction) && graph.connected(b, direction)) {
            return 6;
        }
        return graph.mouth(a, direction) && graph.mouth(b, direction) ? 6 : 0;
    }

    private static int count(RiverTopology graph, int index, int first, int second) {
        return (graph.connected(index, first) || graph.mouth(index, first) ? 1 : 0)
                + (graph.connected(index, second) || graph.mouth(index, second) ? 1 : 0);
    }
}
