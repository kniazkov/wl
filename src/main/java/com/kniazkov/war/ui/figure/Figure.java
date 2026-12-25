package com.kniazkov.war.ui.figure;

import com.kniazkov.war.core.unit.UnitType;
import java.awt.Color;
import java.awt.Graphics2D;
import java.util.Map;
import java.util.function.Consumer;

import static java.util.Map.entry;

/** Векторные значки для карты, строя и карточек. Во всех размерах координаты задают центр значка. */
public final class Figure {
    private static final Map<String, Consumer<Brush>> TROOPS = Map.ofEntries(
            entry("spearman", Warriors::spearman),
            entry("archer", Warriors::archer),
            entry("heavy_infantry", Warriors::infantry),
            entry("knight", Warriors::knight),
            entry("wizard", Warriors::wizard),
            entry("cavalry", Beasts::cavalry),
            entry("pegasus", Beasts::pegasus),
            entry("griffin", Beasts::griffin),
            entry("wolf", Beasts::wolf),
            entry("elephant", Beasts::elephant),
            entry("giant", Monsters::giant),
            entry("orc", Monsters::orc),
            entry("minotaur", Monsters::minotaur),
            entry("devil", Monsters::devil),
            entry("demon", Monsters::demon),
            entry("dragon", Monsters::dragon),
            entry("ship", Artillery::ship),
            entry("catapult", Artillery::catapult));

    private Figure() {
    }

    /**
     * Рисует воина в цветах его стороны.
     * @param g холст
     * @param type вид воина
     * @param color цвет стороны или невыбранной карточки
     * @param x центр по горизонтали
     * @param y центр по вертикали
     * @param size сторона квадрата
     */
    public static void draw(Graphics2D g, UnitType type, Color color, int x, int y, int size) {
        paint(g, TROOPS.get(type.code()), color, x, y, size);
    }

    /**
     * Рисует мечи на месте выбывшего.
     * @param g холст
     * @param x центр по горизонтали
     * @param y центр по вертикали
     * @param size сторона квадрата
     */
    public static void swords(Graphics2D g, int x, int y, int size) {
        paint(g, Artillery::swords, new Color(0xB53330), x, y, size);
    }

    private static void paint(Graphics2D g, Consumer<Brush> icon, Color flag, int x, int y, int size) {
        var copy = (Graphics2D) g.create();
        try {
            copy.translate(x, y);
            copy.scale(size / 96.0, size / 96.0);
            copy.translate(-48, -48);
            icon.accept(new Brush(copy, flag));
        } finally {
            copy.dispose();
        }
    }
}
