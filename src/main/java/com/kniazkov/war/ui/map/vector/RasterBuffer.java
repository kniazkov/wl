package com.kniazkov.war.ui.map.vector;

import java.awt.image.DataBufferInt;

/** Учёт самостоятельного буфера, без скрытого хранения большого родительского растра. */
final class RasterBuffer {
    private RasterBuffer() {
    }

    static long bytes(RasterBlock block) {
        var image = block.image();
        if (!(image.getRaster().getDataBuffer() instanceof DataBufferInt data)
                || data.getNumBanks() != 1 || data.getOffset() != 0
                || data.getSize() != (long) image.getWidth() * image.getHeight()
                || data.getData().length != data.getSize()) {
            throw new IllegalArgumentException("Блок должен владеть самостоятельным буфером");
        }
        return Math.multiplyExact(4L, data.getSize());
    }
}
