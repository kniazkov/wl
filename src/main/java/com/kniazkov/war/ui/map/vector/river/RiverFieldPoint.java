package com.kniazkov.war.ui.map.vector.river;

/**
 * Численные параметры русла и его сопряжения с морской кромкой.
 * @param channel исходная перспективная проекция
 * @param protectedChannel возмущённое защищённое русло
 * @param distance окончательное знаковое водное поле
 * @param inland вес речного материала
 * @param bankFace вес видимой поверхности дальнего берега
 * @param weights веса окружающего рельефа
 */
public record RiverFieldPoint(RiverChannelPoint channel, float protectedChannel, float distance,
                              float inland, float bankFace, RiverWeights weights) {
    /** {@return положительный отсчёт геометрической водной поверхности} */
    public boolean wet() {
        return distance > 0;
    }
}
