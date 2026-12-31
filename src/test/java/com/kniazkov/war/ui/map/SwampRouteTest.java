package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.ui.map.SwingRasterFixture.edt;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Маршрут и миникарта не зависят от новой растровой поверхности болот. */
final class SwampRouteTest {
    @TempDir
    Path root;

    @Test
    void pendingRouteDotsAndSelectionKeepTheirWorldCoordinates() throws Exception {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", Clock.systemUTC());
            long number = games.create(SwampGameTest.game());
            try (var queue = games.open(number, SaveFailure::exit)) {
                var initial = queue.current();
                var unit = initial.screen().inspection().ownStack(new Cell(5, 5)).orElseThrow().units().getFirst();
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
                    SwampGameTest.await(page);
                    var vector = edt(page::paint);
                    var route = order.order().route();
                    MapRouteComparisonTest.verifyRoute(classic, vector,
                            route.subList(order.order().cursor(), route.size()));
                    MapBackgroundComparisonTest.cropSame(classic, vector, 880, 16, 256, 346);
                    assertSame(positioned, queue.current());
                    assertTrue(page.sent().isEmpty());
                    assertTrue(control.sent().isEmpty());
                } finally {
                    page.close();
                    control.close();
                }
            }
        }
    }
}
