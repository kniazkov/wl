package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import com.kniazkov.war.ui.desk.Ink;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.ui.map.SwingRasterFixture.edt;
import static com.kniazkov.war.ui.map.SwingRasterFixture.eventually;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapRouteComparisonTest {
    @TempDir
    Path root;

    @Test
    void pendingRouteDotsRemainAtTheSameWorldCoordinatesInBothPaths() throws Exception {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", Clock.systemUTC());
            long number = games.create(ComparisonGameFixture.game(Optional.of(Side.RED)));
            try (var queue = games.open(number, SaveFailure::exit)) {
                var initial = queue.current();
                var unit = initial.screen().inspection().ownStack(ComparisonGameFixture.FIELD)
                        .orElseThrow().units().getFirst();
                var move = new FieldCommand.MoveTo(Set.of(unit.id()), new Cell(23, 5));
                assertTrue(queue.commands(Side.RED).submit(new CommandRequest(initial.key(Side.RED), move))
                        .toCompletableFuture().get(10, TimeUnit.SECONDS).changed());
                var positioned = queue.current();
                var order = positioned.screen().inspection().ownOrders().getFirst();
                var control = edt(() -> ComparisonGameFixture.legacy(positioned, "ru"));
                var page = edt(() -> new ComparisonGameFixture(positioned, "ru"));
                try {
                    int x = order.origin().x() * Camera.TILE + 18;
                    int y = order.origin().y() * Camera.TILE + 18;
                    var classic = edt(() -> {
                        control.click(x, y);
                        page.click(x, y);
                        return control.paint();
                    });
                    eventually(() -> page.raster().activeCount() == 0);
                    var route = order.order().route();
                    verifyRoute(classic, edt(page::paint), route.subList(order.order().cursor(), route.size()));
                    assertSame(positioned, queue.current());
                    assertTrue(page.sent().isEmpty());
                    assertTrue(control.sent().isEmpty());
                    assertEquals(0, control.raster().usedBytes());
                } finally {
                    page.close();
                    control.close();
                }
            }
        }
    }

    private static void verifyRoute(BufferedImage classic, BufferedImage vector, List<Cell> path) {
        int dots = 0;
        for (var cell : path) {
            int x = cell.x() * Camera.TILE + 18;
            int y = cell.y() * Camera.TILE + 18;
            if (x < 864 && y < 504) {
                int color = classic.getRGB(x, y);
                if (color == Ink.GOLD.getRGB() || color == Color.WHITE.getRGB()) {
                    assertEquals(color, vector.getRGB(x, y));
                    dots++;
                }
            }
        }
        assertTrue(dots > 0, "На карте должен быть виден оставшийся маршрут");
    }

}
