package com.kniazkov.war.rules.movement;

/** Общие чистые сравнения объектных меток и строк арены P03. */
final class UniformLabelOrder {
    private UniformLabelOrder() {
    }

    static int queue(int cost, long serial, int otherCost, long otherSerial) {
        int order = Integer.compare(cost, otherCost);
        return order == 0 ? Long.compare(serial, otherSerial) : order;
    }

    static int preference(int cost, int benefit, int overlap, int otherCost, int otherBenefit, int otherOverlap) {
        int order = Integer.compare(cost, otherCost);
        if (order == 0) {
            order = Integer.compare(otherOverlap, overlap);
        }
        return order == 0 ? Integer.compare(otherBenefit, benefit) : order;
    }
}
