package com.kniazkov.war.ui.map.vector.forest;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** Приватная сборка упорядоченных заливок ствола и кроны. */
final class TreeParts {
    private final List<TreePart> parts = new ArrayList<>();

    TreeParts() {
        // Литеральные координаты stem() точнее десятых и переносятся без округления.
        add(new Color(0x302d1c), new TreePath().move(-1.1, 0).exact(-.5, -10).exact(.7, -10)
                .exact(1, 0).exact(2.2, .8).exact(.2, .35).exact(-1.9, .6).close());
        var highlight = new TreePath();
        // Начало -.65,-.1 также является исходной константой, не вызовом pt().
        highlight.moveExact(-.65, -.1).exact(-.4, -6).exact(.05, -1.1).exact(-.1, -.25).close();
        add(new Color(0x95673c), highlight);
    }

    void add(Color color, TreePath path) {
        parts.add(new TreePart(color, path));
    }

    TreeSample build(boolean conifer) {
        return new TreeSample(conifer, List.copyOf(parts));
    }
}
