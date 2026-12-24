package com.kniazkov.war.session;

import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.FieldCommand.MoveTo;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.command.CommandExecutor;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.RoundProgress;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Общие проверки переходов. Каждую продолжимую позицию загружаем заново. */
final class Orders {
    static final Cell HOME = new Cell(3, 3);
    static final Cell ENEMY = new Cell(28, 28);
    static final Cell FIELD = new Cell(10, 10);
    static final UnitCatalog TYPES = UnitCatalog.V1;

    private Orders() {
    }

    static WorldMapBuilder map() {
        return new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY));
    }

    static Map<Cell, CastleState> castles() {
        var spec = new CastleSpec(35, List.of(TYPES.spearman(), TYPES.catapult()));
        return Map.of(HOME, CastleState.starting(spec, Side.RED), ENEMY, CastleState.starting(spec, Side.BLUE));
    }

    static WorldState world() {
        return new WorldState(map().build(), castles());
    }

    static GameState start(WorldState world) {
        var funded = world.economy().credit(Side.RED, 2000).economy().credit(Side.BLUE, 2000);
        return advance(GameState.start(funded, Side.RED, 17));
    }

    static GameState advance(GameState game) {
        var current = game;
        while (current.turn().phase() != TurnPhase.ORDERS) {
            var step = RoundProgress.INSTANCE.advance(current);
            assertEquals(CommandResult.Applied.INSTANCE, step.result());
            current = step.state();
        }
        return current;
    }

    static MoveTo to(Cell cell, UnitId... members) {
        return new MoveTo(Set.of(members), cell);
    }

    static GameState apply(GameState game, Command command) {
        return apply(game, Side.RED, command);
    }

    static GameState apply(GameState game, Side side, Command command) {
        var result = CommandExecutor.INSTANCE.execute(game, side, command);
        assertEquals(CommandResult.Applied.INSTANCE, result.result(), command.toString());
        var next = result.state();
        if (next.turn().phase() != TurnPhase.CLOSED) {
            var restored = GameState.restore(next.world().map(), next.snapshot());
            assertEquals(next.snapshot(), restored.snapshot());
            return restored;
        }
        return next;
    }

    static void reject(GameState game, Side side, Command command, RejectionReason reason) {
        var result = CommandExecutor.INSTANCE.execute(game, side, command);
        assertEquals(new CommandResult.Rejected(reason), result.result(), command.toString());
        assertSame(game, result.state());
    }

    static void unchanged(GameState game, Command command) {
        var result = CommandExecutor.INSTANCE.execute(game, Side.RED, command);
        assertSame(CommandResult.Unchanged.INSTANCE, result.result());
        assertSame(game, result.state());
    }
}
