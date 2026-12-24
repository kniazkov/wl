package com.kniazkov.war.app;

import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.generation.content.ContentPlan;
import com.kniazkov.war.generation.content.ContentResult;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** От параметров карты с максимальной долей гор до продолжения партии из двух файлов. */
final class GeneratedGameTest {
    @TempDir
    Path root;

    @Test
    void mountainMainlandSurvivesRestartWithAllDefendersAndHiddenPrizes() throws IOException {
        var ready = mainland();
        var colors = List.of(Side.BLUE, Side.RED);
        var initial = GeneratedGame.start(ready, 0, colors, 98L);
        var world = initial.world();
        assertEquals(TurnPhase.PAYROLL, initial.turn().phase());
        assertEquals(25, world.ruins().specs().size());
        assertEquals(12, world.snapshot().bags().size());
        assertEquals(49, ready.variants().getFirst().castles().size());
        for (int index = 0; index < colors.size(); index++) {
            var cell = ready.roads().placement().starts().get(index);
            var state = world.castles().at(cell);
            assertEquals(colors.get(index), state.owner());
            assertEquals(SideEconomy.INITIAL, world.economy().of(colors.get(index)));
            assertEquals(1, state.fortification());
            assertTrue(state.order().isEmpty());
            var stack = world.troops().stackAt(cell).orElseThrow();
            var types = stack.members().stream().map(id -> world.unit(id).orElseThrow().type()).toList();
            assertEquals(List.of(state.spec().startingCompanion(), UnitCatalog.V1.knight()), types);
        }
        long number;
        try (var files = GameDirectory.open(root)) {
            number = new SavedGames(files, "test", Clock.systemUTC()).create(initial);
        }
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            try (var queue = games.open(number, SaveFailure::exit)) {
                var loaded = queue.current().game();
                assertNotSame(world.map(), loaded.world().map());
                assertEquals(initial.snapshot(), loaded.snapshot());
                assertEquals(ready.ruins(), loaded.world().ruins().specs());
            }
        }
    }

    @Test
    void cannotReplaceAPlayerOrAssignTwoStartsToOneColor() {
        var ready = mainland();
        assertThrows(IllegalArgumentException.class, () ->
                GeneratedGame.start(ready, 0, List.of(Side.RED, Side.RED), 1));
        assertThrows(IllegalArgumentException.class, () ->
                GeneratedGame.start(ready, 0, List.of(Side.RED, Side.BLACK), 1));
        assertThrows(IndexOutOfBoundsException.class, () ->
                GeneratedGame.start(ready, -1, ready.game().sides(), 1));
    }

    private ContentResult.Ready mainland() {
        var map = new MapOptions(Size.MEDIUM, Geography.MAINLAND, new TerrainShares(35, 25, 25, 15),
                Density.MEDIUM, Density.MEDIUM);
        var plan = new ContentPlan(new NewGame(map, Side.BLUE, List.of(Side.RED, Side.BLUE)), 1L);
        return assertInstanceOf(ContentResult.Ready.class, plan.attempt(1));
    }
}
