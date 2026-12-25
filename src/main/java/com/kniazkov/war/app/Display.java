package com.kniazkov.war.app;

import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;

/** Граница с оконной системой. Тот же интерфейс работает с внеэкранной поверхностью проверок. */
interface Display {
    GamePanel panel();

    int limit(boolean fullscreen);

    void configure(Preferences preferences);

    void dispose();
}
