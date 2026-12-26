package com.kniazkov.war.ai.response;

import java.util.Comparator;
import java.util.List;

/** Сравнение канонических последовательностей без зависимости от обхода коллекций. */
final class Lexicographic {
    private Lexicographic() {
    }

    static <T> int compare(List<T> first, List<T> second, Comparator<T> order) {
        for (int index = 0; index < Math.min(first.size(), second.size()); index++) {
            int result = order.compare(first.get(index), second.get(index));
            if (result != 0) {
                return result;
            }
        }
        return Integer.compare(first.size(), second.size());
    }
}
