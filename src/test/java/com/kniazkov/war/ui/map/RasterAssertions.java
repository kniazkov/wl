package com.kniazkov.war.ui.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Общие ожидания реального фонового исполнителя для тестов пакета app. */
public final class RasterAssertions {
    private RasterAssertions() {
    }

    /**
     * Дожидается готового нового фона не в EDT, с прежним контрольным сроком.
     * @param display исполнитель
     * @throws InterruptedException ожидание прервано
     */
    public static void ready(RasterDisplay display) throws InterruptedException {
        SwingRasterFixture.eventually(() -> display.activeCount() == 0);
        assertTrue(display.usedBytes() > 0);
        assertEquals(0, display.reservedBytes());
    }

    /** {@return исполнитель завершил новый фон и держит готовые блоки} */
    public static boolean settled(RasterDisplay display) {
        return display.activeCount() == 0 && display.usedBytes() > 0 && display.reservedBytes() == 0;
    }

    /** {@return выполняются холодные работы и ещё нет готового блока} */
    public static boolean cold(RasterDisplay display) {
        return display.activeCount() > 0 && display.usedBytes() == 0;
    }

    /**
     * Проверяет фактический выход всех работников закрытой страницы.
     * @param display исполнитель
     * @throws InterruptedException ожидание прервано
     */
    public static void terminated(RasterDisplay display) throws InterruptedException {
        SwingRasterFixture.eventually(display::terminated);
        assertEquals(0, display.usedBytes());
        assertEquals(0, display.reservedBytes());
    }
}
