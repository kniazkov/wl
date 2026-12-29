package com.kniazkov.war.ui.map.vector.river;

/** Общий узел двух соседних секций или реального устья. */
record RiverPort(RiverPoint point, int direction, boolean mouth) {
}
