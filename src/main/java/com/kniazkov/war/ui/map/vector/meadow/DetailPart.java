package com.kniazkov.war.ui.map.vector.meadow;

import java.awt.Color;
import java.awt.Shape;

/** Внутренняя заливка образца; геометрия после создания образца не изменяется. */
record DetailPart(Shape shape, Color color) {
}
