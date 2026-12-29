package com.kniazkov.war.ui.map.vector.river;

import java.awt.geom.Path2D;

/** Две квадратичные кривые с общими концами в мировых десятых пикселя. */
record RiverStreakMark(RiverStreakBand band, int x, int y, int qx, int qy, int ex, int ey, int bx, int by) {
    void append(Path2D.Float path) {
        path.moveTo(x / 10.0, y / 10.0);
        path.quadTo(qx / 10.0, qy / 10.0, ex / 10.0, ey / 10.0);
        path.quadTo(bx / 10.0, by / 10.0, x / 10.0, y / 10.0);
        path.closePath();
    }

    RiverWaveBounds bounds() {
        return new RiverWaveBounds(RiverWaveBounds.lower(x, qx, ex, bx), RiverWaveBounds.lower(y, qy, ey, by),
                RiverWaveBounds.upper(x, qx, ex, bx), RiverWaveBounds.upper(y, qy, ey, by));
    }
}
