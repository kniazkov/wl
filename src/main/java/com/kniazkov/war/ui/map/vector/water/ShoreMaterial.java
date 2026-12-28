package com.kniazkov.war.ui.map.vector.water;

/** Семь независимых скалярных материалов исходного макета воды. */
public enum ShoreMaterial {
    /** Общий береговой вал. */
    BANK,
    /** Песчаная кромка равнины. */
    SAND,
    /** Каменная береговая кромка холмов и гор. */
    CLIFF,
    /** Тёмная кромка леса. */
    FRINGE,
    /** Глубина воды с возмущением течения. */
    DEPTH,
    /** Контактная тень от суши. */
    SHADE,
    /** Прибой на мелководье. */
    SURF;

    boolean outside(double distance) {
        return distance < -23 || ordinal() >= DEPTH.ordinal() && distance < 0;
    }

    float value(ShoreMaterialPoint point, ShoreNoise noise) {
        if (outside(point.distance())) {
            return 0;
        }
        return (float) switch (this) {
            case BANK -> point.bank(noise, 1.4);
            case SAND -> point.sand(noise);
            case CLIFF -> point.cliff(noise);
            case FRINGE -> point.fringe(noise);
            case DEPTH -> point.depth(noise);
            case SHADE -> point.shade(noise);
            case SURF -> point.surf(noise);
        };
    }
}
