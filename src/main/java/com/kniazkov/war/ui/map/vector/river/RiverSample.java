package com.kniazkov.war.ui.map.vector.river;

/**
 * Отсчёт канала в мировых логических пикселях. Касательная задаёт ось,
 * а не физическое направление течения; её знак выбран канонически.
 * @param distance знаковое расстояние до берега, положительное в воде
 * @param transverse поперечное смещение относительно ближайшей оси
 * @param tangentX горизонтальная компонента единичной касательной
 * @param tangentY вертикальная компонента единичной касательной
 */
public record RiverSample(double distance, double transverse, double tangentX, double tangentY) {
    /** {@return принадлежность каналу до перекрытия другими слоями} */
    public boolean wet() {
        return distance > 0;
    }
}
