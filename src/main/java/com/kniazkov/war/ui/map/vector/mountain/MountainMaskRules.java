package com.kniazkov.war.ui.map.vector.mountain;

/** Источник фактических скал и геометрического ограничения переднего склона. */
interface MountainMaskRules {
    boolean rock(int column, int row);

    Clearance clearance(int x, int y, double depth);

    boolean protectedPoint(int x, int y);

    default boolean contactExcluded(int x, int y) {
        return protectedPoint(x, y);
    }

    /** Признак передней стороны и расстояние до края проезда до проекции. */
    record Clearance(boolean near, double distance) {
    }
}
