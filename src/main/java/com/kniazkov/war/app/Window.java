package com.kniazkov.war.app;

import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JFrame;

/** Окно приложения с учётом рабочей области и системного масштаба текущего монитора. */
final class Window implements Display {
    private final JFrame frame = new JFrame("WL");
    private final GamePanel panel = new GamePanel();
    private Preferences options = Preferences.DEFAULT;
    private Runnable close = frame::dispose;
    private Rectangle normal;

    Window() {
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.setContentPane(panel);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                close.run();
            }
        });
        frame.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent event) {
                if (frame.isShowing() && full() != frame.isUndecorated()) {
                    configure(options);
                }
            }
        });
    }

    @Override
    public GamePanel panel() {
        return panel;
    }

    void onClose(Runnable action) {
        close = action;
    }

    @Override
    public void dispose() {
        frame.dispose();
    }

    private double system() {
        return frame.getGraphicsConfiguration().getDefaultTransform().getScaleX();
    }

    private Rectangle bounds(boolean full) {
        var config = frame.getGraphicsConfiguration();
        var screen = new Rectangle(config.getBounds());
        if (!full) {
            var margins = Toolkit.getDefaultToolkit().getScreenInsets(config);
            screen.x += margins.left;
            screen.y += margins.top;
            screen.width -= margins.left + margins.right;
            screen.height -= margins.top + margins.bottom;
        }
        return screen;
    }

    @Override
    public int limit(boolean fullscreen) {
        var area = bounds(fullscreen);
        var border = frame.getInsets();
        int w = area.width - (!fullscreen ? border.left + border.right : 0);
        int h = area.height - (!fullscreen ? border.top + border.bottom : 0);
        return Preferences.limit((int) (w * system()), (int) (h * system()));
    }

    private boolean full() {
        var area = bounds(false);
        var border = frame.getInsets();
        return options.fullscreen() || (area.width - border.left - border.right) * system() < 1152
                || (area.height - border.top - border.bottom) * system() < 600;
    }

    @Override
    public void configure(Preferences settings) {
        options = settings;
        panel.configure(options);
        if (!frame.isDisplayable()) {
            frame.pack();
        }
        boolean full = full();
        var area = bounds(full);
        if (frame.isUndecorated() != full) {
            if (full && frame.isShowing()) {
                normal = frame.getBounds();
            }
            frame.dispose();
            frame.setUndecorated(full);
            frame.pack();
        }
        if (full) {
            frame.setMinimumSize(new Dimension(1, 1));
            frame.setBounds(area);
        } else {
            windowed(area);
        }
        frame.setVisible(true);
        panel.requestFocusInWindow();
    }

    private void windowed(Rectangle area) {
        var border = frame.getInsets();
        int horizontal = border.left + border.right;
        int vertical = border.top + border.bottom;
        int w = (int) Math.ceil(1152 / system()) + horizontal;
        int h = (int) Math.ceil(600 / system()) + vertical;
        frame.setMinimumSize(new Dimension(w, h));
        double factor = options.effective(system(), limit(false)) / (100 * system());
        int width = (int) Math.ceil(factor * 1152) + horizontal;
        int height = (int) Math.ceil(factor * 600) + vertical;
        var size = normal == null ? frame.getBounds() : normal;
        boolean center = normal == null && !frame.isShowing();
        int ww = Math.min(area.width, Math.max(size.width, width));
        int hh = Math.min(area.height, Math.max(size.height, height));
        int x = center ? area.x + (area.width - ww) / 2 : Math.clamp(size.x, area.x, area.x + area.width - ww);
        int y = center ? area.y + (area.height - hh) / 2 : Math.clamp(size.y, area.y, area.y + area.height - hh);
        frame.setBounds(x, y, ww, hh);
        normal = null;
    }
}
