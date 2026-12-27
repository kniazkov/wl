package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

/** Маска только запрашиваемой области: горизонтальные полосы общего грунта равнины, холмов и скал. */
final class GroundMask {
    private GroundMask() {
    }

    static Path2D path(LandscapeGeometry geometry, WorldBounds area) {
        int left = Math.clamp((int) Math.floor(area.left()), 0, geometry.size());
        int right = Math.clamp((int) Math.ceil(area.right()), 0, geometry.size());
        int top = Math.clamp((int) Math.floor(area.top()), 0, geometry.size());
        int bottom = Math.clamp((int) Math.ceil(area.bottom()), 0, geometry.size());
        var path = new Path2D.Double();
        for (int y = top; y < bottom; y++) {
            int x = left;
            while (x < right) {
                if (!LandscapeGeometry.reliefGround(geometry.terrain(new Cell(x, y)))) {
                    x++;
                } else {
                    int first = x++;
                    while (x < right && LandscapeGeometry.reliefGround(geometry.terrain(new Cell(x, y)))) {
                        x++;
                    }
                    path.append(new Rectangle2D.Double(first, y, x - first, 1), false);
                }
            }
        }
        return path;
    }
}
