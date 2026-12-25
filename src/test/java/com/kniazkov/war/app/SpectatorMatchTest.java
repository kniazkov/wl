package com.kniazkov.war.app;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.desk.GamePanel;
import java.awt.EventQueue;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Обычный игровой цикл сам передаёт ход от одного ИИ другому и объявляет победителя. */
final class SpectatorMatchTest {
    @Test
    void runsToVictoryWithoutInputOrRedPlayer(@TempDir Path root) throws Exception {
        try (var profile = GameProfile.open(root); var loader = new MapLoader()) {
            var games = profile.games();
            long number = games.create(raid());
            awaitVictory(number, loader.open(games, number, SaveFailure::exit));
        }
    }

    private void awaitVictory(long number, CommandQueue queue) throws Exception {
        assertEquals(Optional.of(Side.YELLOW), queue.current().game().turn().side());
        var winner = new CompletableFuture<Side>();
        var match = new AtomicReference<Match>();
        try (var subscription = queue.screenPositions().subscribe(Runnable::run, view -> {
            if (view.pendingDecision().orElse(null) instanceof MessageView.Victory victory) {
                winner.complete(victory.winner());
            }
        })) {
            EventQueue.invokeAndWait(() -> {
                var panel = new GamePanel();
                panel.setSize(1152, 600);
                match.set(new Match(number, queue, panel, () -> { }, () -> { }, winner::completeExceptionally));
                match.get().resume();
            });
            try {
                assertEquals(Side.BLACK, winner.get(15, TimeUnit.SECONDS));
            } finally {
                EventQueue.invokeAndWait(match.get()::close);
            }
        }
    }

    private GameState raid() {
        var yellow = new Cell(3, 3);
        var black = new Cell(28, 28);
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, yellow))
                .place(new MapObject(MapObject.Type.CASTLE, black));
        var types = UnitCatalog.V1;
        var spec = new CastleSpec(35, List.of(types.spearman()));
        var world = new WorldState(map.build(), Map.of(yellow, CastleState.starting(spec, Side.YELLOW),
                black, CastleState.starting(spec, Side.BLACK)));
        var army = world.troops().add(types.knight(), Side.BLACK, new Cell(5, 3));
        return GameState.start(army.state(), Optional.empty(), 23);
    }
}
