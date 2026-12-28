package com.kniazkov.war.ui.map.vector;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Objects;

/** Чистая растеризация одного блока: без очереди, кэша, Swing и полного изображения мира. */
public final class BlockRasterizer {
    /** Сторона внутренней области блока в клетках. */
    public static final int BLOCK_CELLS = 16;
    private final VectorScene scene;
    private final ScenePainter painter;
    private final RasterPadding padding;

    /**
     * Создаёт независимый растеризатор уже подготовленной сцены.
     * @param scene неизменяемое описание мира
     * @param painter художник ограниченной области
     * @param padding запас выбранного художника
     */
    public BlockRasterizer(VectorScene scene, ScenePainter painter, RasterPadding padding) {
        this.scene = Objects.requireNonNull(scene, "scene");
        this.painter = Objects.requireNonNull(painter, "painter");
        this.padding = Objects.requireNonNull(padding, "padding");
    }

    /**
     * Вычисляет согласованные физические границы и запас до выделения изображения.
     * @param column номер блока по горизонтали от начала мира
     * @param row номер блока по вертикали от начала мира
     * @param scale физический масштаб
     * @return границы и объём буферов для этого блока
     */
    public RasterPlan plan(int column, int row, RasterScale scale) {
        int size = scene.geometry().size();
        int count = (size + BLOCK_CELLS - 1) / BLOCK_CELLS;
        if (column < 0 || row < 0 || column >= count || row >= count) {
            throw new IndexOutOfBoundsException("Блок вне карты");
        }
        var interior = interior(size, column, row, scale);
        var expanded = padding.expand(interior, scale);
        var area = expanded.world(scale);
        return new RasterPlan(interior, expanded, area, painter.scratchBytes(expanded, area));
    }

    static DeviceBounds interior(int size, int column, int row, RasterScale scale) {
        int x = column * BLOCK_CELLS;
        int y = row * BLOCK_CELLS;
        return new DeviceBounds(scale.edgeX(x), scale.edgeY(y),
                scale.edgeX(Math.min(size, x + BLOCK_CELLS)), scale.edgeY(Math.min(size, y + BLOCK_CELLS)));
    }

    /**
     * Выбирает все пересекающие запас фигуры, рисует один раз в мировых координатах,
     * затем копирует только внутреннюю область в самостоятельный буфер.
     * @param column номер блока по горизонтали
     * @param row номер блока по вертикали
     * @param scale физический масштаб
     * @return готовое изображение без рабочего запаса
     */
    public RasterBlock rasterize(int column, int row, RasterScale scale) {
        return rasterize(plan(column, row, scale), scale);
    }

    // План уже вычислен работником и именно под него выдан резерв.
    RasterBlock rasterize(RasterPlan plan, RasterScale scale) {
        var buffer = draw(plan, scale);
        return new RasterBlock(scale, plan.interior(), crop(buffer, plan));
    }

    // Только две физические области, без обращения к художнику. Дешёвая
    // нижняя граница для приоритета и отказа от заведомо лишнего плана.
    long minimumBytes(int column, int row, RasterScale scale) {
        var inner = interior(scene.geometry().size(), column, row, scale);
        return Math.addExact(inner.bytes(), padding.expand(inner, scale).bytes());
    }

    private BufferedImage draw(RasterPlan plan, RasterScale scale) {
        var bounds = plan.padded();
        var image = new BufferedImage(bounds.width(), bounds.height(), BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.translate(-bounds.left(), -bounds.top());
            g.scale(scale.cellWidth(), scale.cellHeight());
            painter.draw(g, scene.geometry(), plan.area(), scene.query(plan.area()));
        } finally {
            g.dispose();
        }
        return image;
    }

    private static BufferedImage crop(BufferedImage buffer, RasterPlan plan) {
        var interior = plan.interior();
        int x = interior.left() - plan.padded().left();
        int y = interior.top() - plan.padded().top();
        var image = new BufferedImage(interior.width(), interior.height(), BufferedImage.TYPE_INT_ARGB_PRE);
        // Подрастр только как источник копирования: готовый блок не удерживает старый DataBuffer.
        var source = buffer.getRaster().createChild(x, y, interior.width(), interior.height(), 0, 0, null);
        image.getRaster().setRect(source);
        return image;
    }
}
