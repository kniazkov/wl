package com.kniazkov.war.ui.map.vector.swamp;

record SwampPoint(float wet, float tone, float pools) {
    static final SwampPoint DRY = new SwampPoint(0, 0, 0);
}
