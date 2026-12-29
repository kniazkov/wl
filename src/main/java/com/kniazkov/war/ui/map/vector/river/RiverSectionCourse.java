package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;

/** Виртуальные 32 отсчёта на клеточную длину; плотность не зависит от числа хорд реализации. */
final class RiverSectionCourse implements RiverStreakCourse {
    private final RiverPerspective perspective;
    private final int owner;
    private final double length;
    private final int size;

    RiverSectionCourse(RiverPerspective perspective, int owner) {
        this.perspective = perspective;
        this.owner = owner;
        var section = perspective.geometry().section(owner);
        double total = 0;
        if (section != null) {
            for (int i = 0; i < section.chords(); i++) {
                total += RiverArcKey.distance(section.endpoint(i, false), section.endpoint(i, true));
            }
        }
        length = total;
        size = total == 0 ? 0 : Math.max(4, (int) Math.ceil(total * 32 / RasterScale.CELL_PIXELS) + 1);
    }

    @Override
    public int size() {
        return size;
    }

    int trials() {
        return (int) Math.ceil(.65 * size);
    }

    @Override
    public Walk start(int index) {
        if (index < 0 || index >= size - 1) {
            throw new IndexOutOfBoundsException("Отсчёт вне секции");
        }
        var section = perspective.geometry().section(owner);
        double position = index * length / (size - 1);
        for (int i = 0; i < section.chords(); i++) {
            var chord = RiverStreakChord.of(perspective, owner, i);
            double chordLength = chord.length();
            if (chordLength > 0 && position < chordLength) {
                return new RiverStreakWalker(perspective, chord, position);
            }
            position -= chordLength;
        }
        throw new IllegalStateException("Потерян мировой отсчёт русла");
    }
}
