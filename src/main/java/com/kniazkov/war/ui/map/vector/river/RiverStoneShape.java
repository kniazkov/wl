package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/** Завершённые тень, фасетки, две ориентированные струи и последняя светлая дуга. */
record RiverStoneShape(RiverStoneCandidate candidate, RiverStoneWake wake, List<RiverStoneLayer> layers) {
    static RiverStoneShape of(RiverStoneCandidate stone, WaveRandom random, boolean river, double direction) {
        var frame = new RiverStoneFrame(stone, .72 + random.next() * .71);
        var top = frame.point(-.47 + random.next() * .6, -.38 - random.next() * .79);
        var a = frame.point(-1, -.05);
        var b = frame.point(.19, .17);
        var c = frame.point(.91, -.09);
        var layers = new ArrayList<RiverStoneLayer>(7);
        layers.add(RiverStoneFrame.polygon(stone.distance() < 0 ? 0x392f1f : 0x0b444e, .57f,
                frame.point(-1.12, .04), frame.point(0, -.5), frame.point(1.49, .12),
                frame.point(.79, .56), frame.point(-.6, .49)));
        layers.add(RiverStoneFrame.polygon(0x494f4e, 1, a, top, frame.point(.55, -.57), c,
                b, frame.point(-.58, .18)));
        layers.add(RiverStoneFrame.polygon(0x85857a, 1, a, top, frame.point(.32, -.45), b));
        layers.add(RiverStoneFrame.polygon(0xc9c6b2, 1, a, top, frame.point(-.4, -.26)));
        RiverStoneWake wake = null;
        if (stone.distance() > 0 && river && stone.radius() > .8) {
            wake = RiverStoneWake.of(stone, direction);
            wakes(layers);
        }
        if (stone.distance() > 0) {
            layers.add(RiverStoneFrame.arc(frame.point(-1.2, .13), frame.point(-.77, .69),
                    frame.point(.45, .36), frame.point(-.54, .27)));
        }
        return new RiverStoneShape(stone, wake, List.copyOf(layers));
    }

    private static void wakes(List<RiverStoneLayer> layers) {
        // Здесь сохраняются сотые локальных координат SVG; округляется
        // только мировая трансформация, а не её уже преобразованные вершины.
        layers.add(new RiverStoneLayer(0xd6fff8, .61f, "MQLQLQQZ", "MQLQLQQZ", true,
                -.95, -.13, -1.1, -1, 1, -.52, 3.2, -1, 1.7, -.23, .21, -.41,
                -.5, .32, .36, .84, 2.9, .62, -1.55, 1.52, -.95, -.13));
        layers.add(new RiverStoneLayer(0xeefffe, .53f, "MLLZMLLZ", "MLLZMLLZ", true,
                1.2, 1.32, 4.5, .96, 1.65, 1.55, .1, -1, 2.65, -1.3, 1, -1.07));
    }

    ShorePlan footprint() {
        // Полный выпуклый охват всех контрольных точек после поворота,
        // включая AA до четырёх логических пикселей при масштабе 1/4.
        Rectangle2D bounds = null;
        for (var layer : layers) {
            var box = layer.shape(wake).getBounds2D();
            bounds = bounds == null ? box : bounds.createUnion(box);
        }
        if (bounds == null) {
            throw new IllegalStateException("Камень без граней");
        }
        return new ShorePlan((int) Math.floor(bounds.getMinX()) - 4, (int) Math.floor(bounds.getMinY()) - 4,
                (int) Math.ceil(bounds.getMaxX()) + 5, (int) Math.ceil(bounds.getMaxY()) + 5);
    }
}
