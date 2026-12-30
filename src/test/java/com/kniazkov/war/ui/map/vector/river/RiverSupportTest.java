package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.Rectangle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверка сокращённой области по прежним независимым полным фазам. */
final class RiverSupportTest {
    @Test
    void drySupportKeepsOldPixelsAtEveryScale() {
        var builder = new WorldMapBuilder(64);
        RiverCases.river(builder, 0, 0, 0, 1, 1, 1, 1, 2,
                7, 2, 7, 3, 8, 3, 8, 4, 7, 4, 63, 63, 63, 62);
        var geography = new LandscapeGeometry(builder.build());
        compare(geography, new Rectangle(-18, -18, 172, 185));
        compare(geography, new Rectangle(6 * 36, 36, 5 * 36, 5 * 36));
        compare(geography, new Rectangle(61 * 36, 61 * 36, 4 * 36, 4 * 36));
    }

    private static void compare(LandscapeGeometry geography, Rectangle logical) {
        var actual = new RiverLandscape(geography);
        var field = new RiverLandscapeField(new RiverGeometry(new RiverTopology(geography)));
        var renderer = new RiverRenderer(field);
        var decor = new RiverDecor(field);
        for (double scale : RiverLandscapeRaster.SCALES) {
            int left = (int) Math.round(logical.x * scale);
            int top = (int) Math.round(logical.y * scale);
            var bounds = new Rectangle(left, top, (int) Math.round(logical.width * scale),
                    (int) Math.round(logical.height * scale));
            var expected = RiverLandscapeRaster.render(bounds, scale, (pen, area) -> {
                renderer.draw(pen, renderer.plan(area));
                decor.draw(pen, decor.plan(area));
            });
            assertArrayEquals(RiverLandscapeRaster.pixels(expected),
                    RiverLandscapeRaster.pixels(RiverLandscapeRaster.render(bounds, scale, actual::draw)),
                    "Сокращённая область при масштабе " + scale);
        }
    }

    @Test
    void rootOutsideRiverIsStrictlyDryEvenBeyondMapAndRegion() {
        var builder = new WorldMapBuilder(64);
        RiverCases.river(builder, 0, 0, 0, 1, 1, 1, 1, 2, 7, 2, 7, 3, 8, 3);
        var geo = new LandscapeGeometry(builder.build());
        var facade = new RiverLandscape(geo);
        var field = new RiverLandscapeField(new RiverGeometry(new RiverTopology(geo)));
        var expected = field.region(new ShorePlan(-72, -72, 361, 217));
        var roots = facade.roots(new WorldBounds(0, 0, 2, 3));
        for (int y = -72; y < 217; y += 7) {
            for (int x = -72; x < 361; x += 11) {
                assertEquals(expected.sample(x, y).distance() < 0, roots.dry(x / 36.0, y / 36.0));
            }
        }
        assertTrue(roots.dry(63.5, 63.5));
    }
}
