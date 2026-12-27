package com.kniazkov.war.ui.map;

import java.awt.Graphics2D;
import java.awt.Rectangle;

/** Неизменяемый фон географии, независимый от владельцев, войск и выделения. */
interface MapBackground {
    /**
     * Рисует географию в мировых пикселях; камера и отсечение уже установлены вызывающим кодом.
     * @param g отдельное перо слоя
     * @param visible видимая область в клетках с запасом по краям
     */
    void draw(Graphics2D g, Rectangle visible);
}
