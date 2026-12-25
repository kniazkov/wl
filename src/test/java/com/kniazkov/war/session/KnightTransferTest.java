package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.MoveTo;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Исполнение P05/P06 через действующий цикл принятия решений компьютера. */
final class KnightTransferTest {
    private static final Cell START = new Cell(1, 10);
    private static final Cell SECOND = new Cell(9, 10);

    @Test
    void computerTurnUsesBothCarriersToApproachTheEnemyCastle() {
        var enemy = new Cell(17, 10);
        var builder = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, Orders.HOME))
                .place(new MapObject(MapObject.Type.CASTLE, enemy));
        for (int x = 1; x < 17; x++) {
            builder.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var world = new WorldState(builder.build(), Map.of(Orders.HOME, Orders.castles().get(Orders.HOME),
                enemy, Orders.castles().get(Orders.ENEMY)));
        var first = world.troops().add(TYPES.griffin(), Side.RED, START);
        var knight = first.state().troops().add(TYPES.knight(), Side.RED, START);
        var second = knight.state().troops().add(TYPES.griffin(), Side.RED, SECOND);
        var game = Orders.start(second.state());
        var computer = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
        boolean firstLeg = false;
        boolean secondLeg = false;
        for (int i = 0; i < 12 && !secondLeg; i++) {
            var command = computer.next(Strait.view(game));
            if (command == EndTurn.INSTANCE) {
                break;
            }
            if (command instanceof MoveTo move && move.units().contains(knight.id())) {
                firstLeg |= move.units().equals(Set.of(knight.id(), first.id())) && move.target().equals(SECOND);
                secondLeg |= move.units().equals(Set.of(knight.id(), second.id()));
            }
            game = Orders.apply(game, command);
        }
        assertTrue(firstLeg);
        assertTrue(secondLeg);
        assertEquals(SECOND, game.world().troops().location(first.id()).orElseThrow());
        assertEquals(0, game.world().unit(knight.id()).orElseThrow().remainingMovement());
    }

}
