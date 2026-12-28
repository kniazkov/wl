package com.kniazkov.war.ui.map.vector.forest;

import java.awt.Color;
import java.util.List;

/** Шесть ярусов хвои, от широких нижних ветвей к узкой освещённой вершине. */
final class SpruceShape {
    private final TreeRandom random;
    private final List<Color> palette;
    private final TreeParts parts = new TreeParts();

    SpruceShape(TreeRandom random, List<Color> palette) {
        this.random = random;
        this.palette = palette;
    }

    TreeSample build() {
        for (int k = 0; k < 6; k++) {
            double y = -3.6 - 2.93 * k;
            double width = (6.9 - .9 * k) * (.89 + random.next() * .19);
            double top = y - 6.9 + k * .22;
            double lean = random.next() * .7 - .35;
            var tier = new Tier(k, y, width, top, lean);
            side(tier, -1);
            side(tier, 1);
            needles(tier);
            var stemLight = new TreePath().move(-.5, y - 4.1).relative(-1.6, 3.8)
                    .relative(1.1, -.7).relative(.5, 1.4).relative(1.6, -.6).close();
            parts.add(palette.get(3 + (k > 2 ? 1 : 0)), stemLight);
        }
        return parts.build(true);
    }

    private void side(Tier tier, int sign) {
        var side = new TreePath().move(tier.lean(), tier.top());
        for (int j = 1; j <= 4; j++) {
            double x = sign * tier.width() * (j / 4.0) * (.82 + random.next() * .22);
            double v = tier.top() + (tier.y() - tier.top()) * j / 4;
            side.line(x, v + .5).line(x * .66, v + .04);
        }
        double w = sign * tier.width();
        double y = tier.y();
        side.line(w, y + random.next() * 1.2).line(w * .51, y + .1).line(w * .4, y + 1.1)
                .line(.1, y + .62).close();
        parts.add(palette.get(sign == 1 ? 0 : 1), side);
    }

    private void needles(Tier tier) {
        for (int i = 0; i < 8; i++) {
            int sign = i % 2 == 1 ? 1 : -1;
            double u = (i / 2) / 4.0;
            double y = tier.y() - u * 4.5;
            double w = sign * tier.width() * (1 - u) * (.76 + random.next() * .32);
            int level = (sign == -1 ? 3 : 1) + (tier.index() > 2 ? 1 : 0) + (random.next() < .33 ? 1 : 0);
            var branch = new TreePath().move(tier.lean(), y - 3.3).line(w * .57, y - 1.2)
                    .line(w, y + .36).line(w * .56, y - .13).line(w * .41, y + .51)
                    .line(0, y - .04).close();
            parts.add(palette.get(level), branch);
            var bright = new TreePath().move(tier.lean(), y - 3.3).line(w * .9, y - .08)
                    .line(w * .49, y - .52).line(w * .48, y - .18).close();
            parts.add(palette.get(level + 1), bright);
        }
    }

    private record Tier(int index, double y, double width, double top, double lean) {
    }
}
