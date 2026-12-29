package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.util.function.Consumer;
import java.util.function.Function;

/** Исходное испытание двух квадратичных дуг, независимо от источника дискретной оси. */
final class RiverStreakGenerator {
    private final Function<RiverStreakShape, Source> fields;
    private final Consumer<RiverStreakMark> receiver;

    RiverStreakGenerator(Function<RiverStreakShape, Source> fields, Consumer<RiverStreakMark> receiver) {
        this.fields = fields;
        this.receiver = receiver;
    }

    void trial(RiverStreakCourse course, WaveRandom random) {
        if (course.size() < 4) {
            return;
        }
        int j = (int) Math.floor(1 + random.next() * (course.size() - 3));
        var walk = course.start(j);
        var p = walk.at(0);
        double offset = (random.next() * 2 - 1) * p.radius();
        int length = 2 + (int) Math.floor(Math.pow(random.next(), 2) * 15);
        var shape = new RiverStreakShape(p, p.offset(offset),
                walk.at((int) Math.round(length * .5)).offset(offset), walk.at(length).offset(offset));
        var source = fields.apply(shape);
        if (source == null || !valid(shape, source)) {
            return;
        }
        double rapids = source.at(p.x(), p.y()).rapids();
        var band = random.next() < .64
                ? rapids > .6 ? RiverStreakBand.RAPIDS : RiverStreakBand.LIGHT : RiverStreakBand.DARK;
        receiver.accept(shape.mark(band));
    }

    private static boolean valid(RiverStreakShape shape, Source source) {
        // Как в исходном JS, не потребляем случайное число цвета при
        // отклонённой геометрии. Региональное отсечение не сдвигает другой trial.
        return source.at(shape.start().x(), shape.start().y()).wet()
                && source.at(shape.mid().x(), shape.mid().y()).wet()
                && source.at(shape.end().x(), shape.end().y()).wet();
    }

    @FunctionalInterface
    interface Source {
        RiverStreakSample at(double x, double y);
    }
}
