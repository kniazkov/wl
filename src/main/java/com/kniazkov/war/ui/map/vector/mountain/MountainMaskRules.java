package com.kniazkov.war.ui.map.vector.mountain;

/** Источник фактических скал и геометрического ограничения переднего склона. */
interface MountainMaskRules {
    boolean rock(int column, int row);

    Clearance clearance(int x, int y, double depth);

    boolean protectedPoint(int x, int y);

    default boolean contactExcluded(int x, int y) {
        return protectedPoint(x, y);
    }

    default boolean screeExcluded(MountainScreeFragment fragment) {
        var area = fragment.footprint();
        for (int y = area.top(); y <= area.bottom(); y++) {
            for (int x = area.left(); x <= area.right(); x++) {
                if (contactExcluded(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Признак передней стороны и расстояние до края проезда до проекции. */
    record Clearance(boolean near, double distance) {
    }
}
