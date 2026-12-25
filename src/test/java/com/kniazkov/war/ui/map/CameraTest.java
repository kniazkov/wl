package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import java.awt.Point;
import java.awt.Rectangle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Обе карты согласованы на краях, в минимальном окне и при полном обзоре. */
final class CameraTest {
    @Test
    void firstAndLastTileAreFullyVisibleEvenWithAnEvenNumberOfColumns() {
        var camera = new Camera(64, new Cell(31, 31));
        camera.fit(864, 504);
        camera.navigate(-50, -50);
        assertEquals(new Rectangle(0, 0, 96, 56), camera.viewport());
        assertEquals(new Cell(0, 0), camera.cell(new Point(0, 0)).orElseThrow());
        assertEquals(new Cell(23, 13), camera.cell(new Point(863, 503)).orElseThrow());
        camera.navigate(255, 255);
        assertEquals(new Rectangle(160, 200, 96, 56), camera.viewport());
        assertEquals(new Cell(63, 63), camera.cell(new Point(863, 503)).orElseThrow());
    }

    @Test
    void blankMarginsCannotBeSelectedOrScrolled() {
        var camera = new Camera(64, new Cell(40, 32));
        camera.fit(2400, 610);
        camera.pan(3, 1);
        assertEquals(256, camera.viewport().width);
        assertEquals(48, camera.left());
        assertTrue(camera.cell(new Point(47, 20)).isEmpty());
        assertTrue(camera.cell(new Point(2352, 20)).isEmpty());
        camera.fit(944, 610);
        assertEquals(new Cell(32, 33), camera.cell(new Point(472, 305)).orElseThrow());
    }
}
