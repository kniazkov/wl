package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.VectorFigure;

/** Уже округлённая точка установки, ровно в тех координатах, в которых её индексируют и рисуют. */
record ForestCandidate(double x, double y, double scale, int sample, boolean foreground) {
    static ForestCandidate at(double x, double y, double scale, int sample) {
        return new ForestCandidate(ForestFootprint.world(x), ForestFootprint.world(y), roundedScale(scale),
                sample, false);
    }

    ForestCandidate adjusted(double multiplier) {
        return new ForestCandidate(x, y, roundedScale(scale * multiplier), sample, true);
    }

    private static double roundedScale(double scale) {
        return Math.round(scale * 100) / 100.0;
    }

    Cell owner() {
        return new Cell((int) Math.floor(x), (int) Math.floor(y));
    }

    VectorFigure figure(Cell owner, int ordinal) {
        return new VectorFigure(FigureLayer.FOREST, owner, ordinal, sample,
                x, y, y, scale, 0, ForestFootprint.bounds(x, y, scale, sample, ordinal));
    }
}
