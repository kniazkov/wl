package com.kniazkov.war.ui.map.vector.river;

/** Шесть численных входов берегового декора, включая защищённый знак. */
interface RiverBankSamples {
    float distance(int x, int y);

    float inland(int x, int y);

    float hill(int x, int y);

    float stone(int x, int y);

    float wood(int x, int y);

    float bank(int x, int y);

    double noise(double x, double y);
}
