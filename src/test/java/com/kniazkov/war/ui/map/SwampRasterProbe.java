package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import com.kniazkov.war.ui.map.vector.swamp.SwampLandscape;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/** Настоящий растеризатор блоков без подключения нового слоя к GamePanel. */
public record SwampRasterProbe(SwampLandscape swamp) implements ScenePainter {
    @Override
    public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
        pen.setColor(MeadowGround.BASE);
        pen.fill(new Rectangle2D.Double(area.left(), area.top(), area.right() - area.left(),
                area.bottom() - area.top()));
        swamp.draw(pen, area);
    }

    @Override
    public long scratchBytes(DeviceBounds padded, WorldBounds area) {
        return swamp.scratchBytes(area);
    }
}
