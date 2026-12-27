package com.kniazkov.war.ui.desk;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.List;
import java.util.Optional;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** Единая поверхность ввода. Смена страницы или размеров снимает захват кнопки мыши. */
public final class GamePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    /** Содержимое текущего экрана. */
    private Page page = sheet -> { };
    /** Действующие параметры масштаба и языка. */
    private Preferences options = Preferences.DEFAULT;
    /** Словарь текущего языка. */
    private Words words = new Words(options.language());
    /** Области для событий по последней разметке. */
    private List<Sheet.Zone> zones = List.of();
    /** Удерживаемый элемент до отпускания кнопки. */
    private Press pressed;
    /** Положение мыши в координатах страницы. */
    private Point mouse = new Point(-1, -1);
    /** Переход от единиц разметки к координатам Swing. */
    private double ratio = 1;
    /** Номер кнопки при обходе с клавиатуры. */
    private int focus = -1;

    /** Подключает обработчики клавиатуры, указателя и смены размера окна. */
    public GamePanel() {
        setBackground(Ink.NIGHT);
        setPreferredSize(new Dimension(1280, 720));
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        var pointer = new Pointer();
        addMouseListener(pointer);
        addMouseMotionListener(pointer);
        addMouseWheelListener(pointer);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                handle(event);
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                reset();
            }
        });
    }

    /**
     * Обновляет язык и масштаб без сброса состояния карты.
     * @param value применённые настройки
     */
    public void configure(Preferences value) {
        options = value;
        words = new Words(value.language());
        reset();
    }

    /**
     * Переключает содержимое без второго окна.
     * @param next новый экран
     */
    public void showPage(Page next) {
        page.inspect(Optional.empty());
        page = next;
        page.repaintWith(this::repaint);
        reset();
        requestFocusInWindow();
    }

    /** Забывает нажатия и кнопки предыдущей версии игрового поля. */
    public void refresh() {
        reset();
    }

    private void reset() {
        zones = List.of();
        pressed = null;
        setCursor(Cursor.getDefaultCursor());
        focus = -1;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            double system = g.getTransform().getScaleX();
            int width = (int) Math.round(getWidth() * system);
            int height = (int) Math.round(getHeight() * system);
            int scale = options.effective(system, Preferences.limit(width, height));
            ratio = Math.min(scale / (100 * system), Math.min(getWidth() / 1152.0, getHeight() / 600.0));
            g.scale(ratio, ratio);
            Ink.smooth(g);
            var sheet = new Sheet(g, words, (int) (getWidth() / ratio), (int) (getHeight() / ratio), mouse);
            page.draw(sheet);
            sheet.focus(focus);
            zones = sheet.zones();
        } finally {
            g.dispose();
        }
    }

    private Sheet.Zone at(Point point) {
        for (var zone : zones.reversed()) {
            if (zone.area().contains(point)) {
                return zone;
            }
        }
        return null;
    }

    private void handle(KeyEvent event) {
        var buttons = zones.stream().filter(zone -> zone.click() != null).toList();
        switch (event.getKeyCode()) {
            case KeyEvent.VK_ESCAPE -> page.back();
            case KeyEvent.VK_TAB -> tab(buttons.size(), event.isShiftDown());
            case KeyEvent.VK_ENTER, KeyEvent.VK_SPACE -> {
                if (focus >= 0 && focus < buttons.size()) {
                    buttons.get(focus).click().run();
                } else if (event.getKeyCode() == KeyEvent.VK_SPACE) {
                    page.key(KeyEvent.VK_SPACE);
                }
            }
            default -> page.key(event.getKeyCode());
        }
        repaint();
    }

    private void tab(int count, boolean reverse) {
        if (count > 0) {
            int step = reverse ? -1 : 1;
            focus = Math.floorMod(focus < 0 && reverse ? -1 : focus + step, count);
        }
    }

    private final class Pointer extends MouseAdapter {
        private Point location(MouseEvent event) {
            return new Point((int) (event.getX() / ratio), (int) (event.getY() / ratio));
        }

        @Override
        public void mousePressed(MouseEvent event) {
            if (SwingUtilities.isRightMouseButton(event)) {
                pressed = null;
                cursor();
                page.inspect(Optional.of(location(event)));
                repaint();
            } else if (SwingUtilities.isLeftMouseButton(event)) {
                requestFocusInWindow();
                focus = -1;
                var point = location(event);
                var zone = at(point);
                pressed = zone == null ? null : new Press(zone, point);
                mouseDragged(event);
            }
        }

        @Override
        public void mouseDragged(MouseEvent event) {
            mouse = location(event);
            if (pressed != null) {
                pressed.drag(mouse);
                cursor();
            }
            repaint();
        }

        @Override
        public void mouseReleased(MouseEvent event) {
            if (SwingUtilities.isRightMouseButton(event)) {
                page.inspect(Optional.empty());
                repaint();
            }
            if (!SwingUtilities.isLeftMouseButton(event)) {
                return;
            }
            var target = pressed;
            pressed = null;
            mouse = location(event);
            if (target != null) {
                target.release(mouse);
            }
            cursor();
            repaint();
        }

        @Override
        public void mouseMoved(MouseEvent event) {
            mouse = location(event);
            cursor();
            repaint();
        }

        private void cursor() {
            int shape = at(mouse) == null ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR;
            if (pressed != null && pressed.panning()) {
                shape = Cursor.MOVE_CURSOR;
            }
            setCursor(Cursor.getPredefinedCursor(shape));
        }

        @Override
        public void mouseExited(MouseEvent event) {
            mouse = new Point(-1, -1);
            repaint();
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent event) {
            var here = location(event);
            page.wheel(here.x, here.y, event.getWheelRotation());
            repaint();
        }
    }
}
