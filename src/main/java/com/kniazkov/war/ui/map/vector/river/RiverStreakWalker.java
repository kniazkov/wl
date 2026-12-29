package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;

/** Локальный обход хорд по общей вершине; не хранит новый граф мира. */
final class RiverStreakWalker implements RiverStreakCourse.Walk {
    private static final double STEP = RasterScale.CELL_PIXELS / 32.0;
    private final RiverPerspective perspective;
    private final RiverStreakChord start;
    private final double position;

    RiverStreakWalker(RiverPerspective perspective, RiverStreakChord start, double position) {
        this.perspective = perspective;
        this.start = start;
        this.position = position;
    }

    @Override
    public RiverStreakPoint at(int steps) {
        if (steps < 0 || steps > 16) {
            throw new IllegalArgumentException("Недопустимая длина следа");
        }
        var chord = start;
        double remaining = position + steps * STEP;
        while (remaining > chord.length()) {
            RiverCancellation.check();
            var next = next(chord);
            if (next == null) {
                return chord.at(chord.length());
            }
            remaining -= chord.length();
            chord = next;
        }
        return chord.at(remaining);
    }

    private RiverStreakChord next(RiverStreakChord chord) {
        var geometry = perspective.geometry();
        int size = geometry.topology().geography().size();
        int x = (int) Math.floor(chord.to().x() / RasterScale.CELL_PIXELS);
        int y = (int) Math.floor(chord.to().y() / RasterScale.CELL_PIXELS);
        var incoming = chord.at(chord.length());
        RiverStreakChord best = null;
        double score = -Double.MAX_VALUE;
        // Хорды секции принадлежат одному каноническому владельцу, в
        // том числе для ширины в две клетки. Общая вершина не выходит
        // за эту окрестность даже у устья или у парного владельца.
        for (int row = Math.max(0, y - 2); row < Math.min(size, y + 3); row++) {
            for (int col = Math.max(0, x - 2); col < Math.min(size, x + 3); col++) {
                int owner = row * size + col;
                var section = geometry.section(owner);
                if (section == null) {
                    continue;
                }
                for (int number = 0; number < section.chords(); number++) {
                    var candidate = RiverStreakChord.of(perspective, owner, number);
                    if (candidate.start() == chord.end() && candidate.length() > 0) {
                        var direction = candidate.at(0);
                        double dot = direction.dx() * incoming.dx() + direction.dy() * incoming.dy();
                        // При равенстве сохраняется первый мировой owner/chord.
                        if (dot > score) {
                            best = candidate;
                            score = dot;
                        }
                    }
                }
            }
        }
        return best;
    }
}
