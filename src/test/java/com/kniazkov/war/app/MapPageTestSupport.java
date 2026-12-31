package com.kniazkov.war.app;

import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.map.MapPage;
import com.kniazkov.war.ui.map.RasterAssertions;
import com.kniazkov.war.ui.map.RasterDisplay;
import java.awt.EventQueue;
import org.junit.jupiter.api.AfterEach;

/** Общая дисциплина закрытия фонового исполнителя тестовых игровых страниц. */
abstract class MapPageTestSupport {
    private MapPage page;
    private RasterDisplay raster;

    void attachBackground(MapPage next, GamePanel panel) {
        page = next;
        raster = new RasterDisplay(panel::repaint);
        page.useRaster(raster);
    }

    void readyBackground() throws InterruptedException {
        RasterAssertions.ready(raster);
    }

    @AfterEach
    void closeBackground() throws Exception {
        if (raster != null) {
            EventQueue.invokeAndWait(() -> {
                page.closeGraphics();
                raster.close();
            });
            RasterAssertions.terminated(raster);
        }
    }
}
