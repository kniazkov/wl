package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.List;

/** Отдельные границы основания, кроны и всех теней, без пиксельного растра. */
public final class ForestFootprint {
    private static final double CELL = RasterScale.CELL_PIXELS;
    private static final double AA = 1 / (RasterScale.MIN_RATIO * CELL);
    private static final int SAPLING = 1;
    private static final int FOREGROUND = 2;

    private ForestFootprint() {
    }

    static int ordinal(int slot, boolean foreground) {
        return 4 * slot + (foreground ? FOREGROUND : 0);
    }

    /**
     * Отличает подлесок от основных деревьев.
     * @param figure посадка леса
     * @return маленький саженец, который не отбрасывает отдельную тень
     */
    public static boolean sapling(VectorFigure figure) {
        return (figure.ordinal() & SAPLING) != 0;
    }

    /**
     * Определяет необходимость дополнительной тени у дороги.
     * @param figure посадка леса
     * @return передний склон обочины с дополнительной тенью
     */
    public static boolean foreground(VectorFigure figure) {
        return (figure.ordinal() & FOREGROUND) != 0 && !sapling(figure);
    }

    /**
     * Наземное основание, а не вертикальная проекция ствола и кроны.
     * @param x основание по абсциссе
     * @param y основание по ординате
     * @param scale масштаб дерева
     * @return полная малая площадка опоры ствола
     */
    public static WorldBounds base(double x, double y, double scale) {
        double dx = 2.2 * scale / CELL;
        double dy = .8 * scale / CELL;
        return new WorldBounds(x - dx, y - dy, x + dx, y + dy);
    }

    /**
     * Полная область деревьев и мягких теней, включая AA.
     * @param figure исходное дерево
     * @return область для индекса, в мировых клетках
     */
    public static WorldBounds bounds(VectorFigure figure) {
        return bounds(figure.x(), figure.y(), figure.scale(), figure.sample(), figure.ordinal());
    }

    static WorldBounds bounds(double x, double y, double scale, int sample, int ordinal) {
        var b = TreeCatalog.sample(sample).bounds(x, y, scale, 0);
        for (var shadow : shadows(x, y, scale, ordinal)) {
            b = new WorldBounds(Math.min(b.left(), shadow.x() - shadow.rx() - AA),
                    Math.min(b.top(), shadow.y() - shadow.ry() - AA),
                    Math.max(b.right(), shadow.x() + shadow.rx() + AA),
                    Math.max(b.bottom(), shadow.y() + shadow.ry() + AA));
        }
        return b;
    }

    /**
     * Точно те же два эллипса, что в woodland(), и третий у ближней обочины.
     * Параметры SVG округляются до десятых логических пикселей отдельно.
     * @param figure посадка леса в мировых клетках
     * @return неизменяемый список теней, пустой для саженца
     */
    public static List<ForestShadow> shadows(VectorFigure figure) {
        return shadows(figure.x(), figure.y(), figure.scale(), figure.ordinal());
    }

    private static List<ForestShadow> shadows(double worldX, double worldY, double s, int ordinal) {
        if ((ordinal & SAPLING) != 0) {
            return List.of();
        }
        double x = worldX * CELL;
        double y = worldY * CELL;
        var broad = shadow(x + 3 * s, y - 2 * s, 13 * s, 9 * s);
        var root = shadow(x + 2, y, 7 * s, 3 * s);
        if ((ordinal & FOREGROUND) != 0) {
            return List.of(broad, root, shadow(x + 3, y - 12 * s, 10 * s, 10 * s));
        }
        return List.of(broad, root);
    }

    private static ForestShadow shadow(double x, double y, double rx, double ry) {
        return new ForestShadow(world(x), world(y), world(rx), world(ry));
    }

    static double world(double logical) {
        return Math.round(logical * 10) / (10.0 * CELL);
    }
}
