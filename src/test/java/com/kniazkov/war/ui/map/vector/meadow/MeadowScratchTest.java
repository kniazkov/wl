package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.RasterScratch;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.geom.AffineTransform;
import java.awt.image.DataBufferInt;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MeadowScratchTest {
    @Test
    void arbitraryRequestShapesShareOneBoundedBackingArray() {
        var scratch = new RasterScratch(AffineTransform.getScaleInstance(36, 54),
                new WorldBounds(0, 0, 2, 2));
        var first = scratch.raster(32, 32);
        var last = scratch.raster(72, 108);
        var buffer = (DataBufferInt) first.getDataBuffer();
        assertSame(buffer, last.getDataBuffer());
        assertEquals(72 * 108, buffer.getData().length);
        assertThrows(IllegalArgumentException.class, () -> scratch.raster(73, 108));
        assertThrows(IllegalArgumentException.class, () -> scratch.raster(Integer.MAX_VALUE, 2));
        assertSame(buffer, scratch.raster(11, 27).getDataBuffer());
    }
}
