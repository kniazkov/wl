package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RoadLine;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainScreeFootprintTest {
    @Test
    void actualThreeRoundedFillsAreWithinConservativeBoundsAtAllAnisotropicScales() {
        var ratios = List.of(.25, .5, .75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);
        for (double sx : ratios) {
            for (double sy : ratios) {
                for (double radius : List.of(.25, .37, .55, .95, 1.45, 1.7)) {
                    validate(new MountainScreeFragment(100, 120, radius, true), sx, sy);
                    validate(new MountainScreeFragment(-1, -2, radius, false), sx, sy);
                }
            }
        }
    }

    private static void validate(MountainScreeFragment fragment, double sx, double sy) {
        var image = new BufferedImage(36, 36, BufferedImage.TYPE_INT_ARGB_PRE);
        double ox = 18.37 - fragment.x() * sx;
        double oy = 17.78 - fragment.y() * sy;
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate(ox, oy);
            g.scale(sx, sy);
            new MountainScreePainter(g).draw(fragment);
        } finally {
            g.dispose();
        }
        var box = fragment.footprint();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != 0) {
                    assertTrue(x + 1 >= ox + box.left() * sx && x <= ox + box.right() * sx
                            && y + 1 >= oy + box.top() * sy && y <= oy + box.bottom() * sy);
                }
            }
        }
    }

    @Test
    void oneShadowAndThreeExactColorsAtEnlargedSample() {
        var image = new BufferedImage(160, 160, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.translate(70, 70);
            g.scale(30, 30);
            new MountainScreePainter(g).draw(new MountainScreeFragment(0, 0, 1.7, true));
        } finally {
            g.dispose();
        }
        // Увеличенный образец: выступ тени вне основной грани, светлая грань и верхний блик.
        int shadow = image.getRGB(130, 82);
        assertEquals(173, shadow >>> 24);
        assertEquals(0xff8d897a, image.getRGB(80, 68));
        assertEquals(0xffc4bba4, image.getRGB(44, 53));
    }

    @Test
    void completeFootprintExcludesRealRoadPassAndAllSiteAliasesEvenWhenCenterIsClear() {
        var map = new WorldMapBuilder(64);
        map.road(new Cell(10, 10)).road(new Cell(11, 11));
        map.terrain(new Cell(14, 13), Terrain.MOUNTAINS).terrain(new Cell(14, 15), Terrain.MOUNTAINS);
        map.place(new MapObject(MapObject.Type.CASTLE, new Cell(20, 20)))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(22, 20)))
                .place(new MapObject(MapObject.Type.LIBRARY, new Cell(23, 20)))
                .place(new MapObject(MapObject.Type.RUINS, new Cell(24, 20)));
        var rules = new MountainMaskWorld(new MountainTerrain(new LandscapeGeometry(map.build()),
                List.of(new Line(new Cell(10, 10), new Cell(11, 11)))));
        // Расстояние центра диагонального фрагмента до дороги >10, но тень/AA входят в полосу.
        reject(rules, new MountainScreeFragment(406, 386, 1.7, true));
        reject(rules, new MountainScreeFragment(14 * 36 + 18, 14 * 36 + 30, 1.7, true));
        for (int y : List.of(20, 21)) {
            reject(rules, new MountainScreeFragment(20 * 36 - 2, y * 36 + 18, 1.7, true));
            reject(rules, new MountainScreeFragment(22 * 36 + 2, (y + 1) * 36 + 2, 1.7, true));
        }
        for (int x : List.of(22, 23, 24)) {
            reject(rules, new MountainScreeFragment(x * 36 + 18, 20 * 36 - 2, 1.7, true));
        }
        assertFalse(rules.screeExcluded(new MountainScreeFragment(1800, 1800, 1.7, true)));
    }

    @Test
    void absoluteScreeHaloFitsExactProjectionAndFieldLimits() {
        int side = MountainFieldPlan.BLOCK_SIDE;
        int margin = (int) Math.ceil(MountainField.MAX_HEIGHT) + 1;
        var plan = new MountainScreePlan(new MountainProjectionPlan(0, 0, side, side, margin));
        var mask = plan.contacts().maskPlan();
        assertEquals(side + 32, mask.width());
        assertEquals(MountainProjectionPlan.MAX_SIDE, mask.width());
        assertEquals(side + 22, mask.height());
        assertEquals(-20, mask.left());
        assertEquals(-15, mask.top());
        assertEquals(side + 12, mask.right());
        assertEquals(side + 7, mask.bottom());
        assertTrue(mask.sourcePlan().height() <= MountainFieldPlan.MAX_SIDE);
        assertEquals(plan.contacts().scratchBytes() + 85, plan.scratchBytes());
    }

    private static void reject(MountainMaskWorld rules, MountainScreeFragment fragment) {
        assertFalse(rules.contactExcluded(fragment.x(), fragment.y()), "Центр свободен: " + fragment);
        assertTrue(rules.screeExcluded(fragment), fragment.toString());
    }

    private record Line(Cell from, Cell to) implements RoadLine {
    }
}
