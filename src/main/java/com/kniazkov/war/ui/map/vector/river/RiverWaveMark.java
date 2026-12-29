package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.WaveBand;
import com.kniazkov.war.ui.map.vector.water.WaveMark;
import java.awt.geom.Path2D;

/** Абсолютные мировые вершины кривой в десятых, включая поворот всех бликов испытания. */
record RiverWaveMark(WaveBand band, int x, int y, int qx, int qy, int dx, int dy, int lx, int ly,
                     boolean inland) {
    static RiverWaveMark of(WaveMark raw, RiverWaveAxis axis) {
        int x = raw.x();
        int y = raw.y();
        int qx = x + raw.qx();
        int qy = y + raw.qy();
        int dx = x + raw.dx();
        int dy = y + raw.dy();
        int lx = dx + raw.lx();
        int ly = dy + raw.ly();
        return new RiverWaveMark(raw.band(), axis.horizontal(x, y), axis.vertical(x, y),
                axis.horizontal(qx, qy), axis.vertical(qx, qy), axis.horizontal(dx, dy), axis.vertical(dx, dy),
                axis.horizontal(lx, ly), axis.vertical(lx, ly), axis.inland());
    }

    void append(Path2D.Float path) {
        path.moveTo(x / 10.0, y / 10.0);
        path.quadTo(qx / 10.0, qy / 10.0, dx / 10.0, dy / 10.0);
        path.lineTo(lx / 10.0, ly / 10.0);
        path.closePath();
    }

    RiverWaveBounds bounds() {
        return new RiverWaveBounds(RiverWaveBounds.lower(x, qx, dx, lx), RiverWaveBounds.lower(y, qy, dy, ly),
                RiverWaveBounds.upper(x, qx, dx, lx), RiverWaveBounds.upper(y, qy, dy, ly));
    }
}
