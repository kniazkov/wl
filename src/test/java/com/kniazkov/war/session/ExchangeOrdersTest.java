package com.kniazkov.war.session;

import com.kniazkov.war.ai.knights.KnightExchange;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand.Direction;
import com.kniazkov.war.core.command.BonusCommand.Transfer;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.core.bonus.Bonus.FLIGHT;
import static com.kniazkov.war.core.bonus.Bonus.INVULNERABILITY;
import static com.kniazkov.war.core.bonus.Bonus.MOVEMENT;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Где можно оставить мешок и кому нужны вещи для уже выданного приказа. */
final class ExchangeOrdersTest {
    private static final Cell EAST = new Cell(FIELD.x() + 1, FIELD.y());

    @Test
    void sharesOnABridgeButNotOverOpenWaterOrMountains() {
        var water = Orders.map().terrain(FIELD, Terrain.WATER);
        var peak = Orders.map().terrain(FIELD, Terrain.MOUNTAINS);
        var bridge = Orders.map().terrain(FIELD, Terrain.RIVER).bridge(FIELD);
        var ai = new KnightExchange();
        assertTrue(ai.next(pair(new WorldState(water.build(), Orders.castles()))).isEmpty());
        assertTrue(ai.next(pair(new WorldState(peak.build(), Orders.castles()))).isEmpty());
        assertTrue(ai.next(pair(new WorldState(bridge.build(), Orders.castles()))).isPresent());
    }

    private PositionInspection pair(WorldState world) {
        var first = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        var second = first.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        return new PositionInspection(second.state().withBonuses(first.id(),
                List.of(FLIGHT, INVULNERABILITY, INVULNERABILITY)), Side.RED);
    }

    @Test
    void protectsAConfirmedCrossingAndItsDeadlineUntilTheOrderIsCancelled() {
        var world = new WorldState(Orders.map().terrain(EAST, Terrain.WATER).build(), Orders.castles());
        var first = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        var second = first.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var route = IntStream.rangeClosed(1, 13).mapToObj(i -> new Cell(FIELD.x() + i, FIELD.y())).toList();
        var ordered = second.state().withBonuses(first.id(), List.of(FLIGHT, MOVEMENT)).troops()
                .assign(Side.RED, Set.of(first.id()), route);
        var ai = new KnightExchange();
        assertTrue(ai.next(new PositionInspection(ordered, Side.RED)).isEmpty());
        var shortTrip = ordered.troops().assign(Side.RED, Set.of(first.id()), route.subList(0, 2));
        var drop = new Transfer(first.id(), Direction.DROP, Set.of(1));
        assertEquals(drop, ai.next(new PositionInspection(shortTrip, Side.RED)).orElseThrow());
    }

    @Test
    void givesTheOnlyShieldToTheKnightFacingADragon() {
        var guard = Orders.world().troops().add(TYPES.dragon(), Side.BLUE, EAST);
        var first = guard.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var second = first.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var world = second.state().withBonuses(first.id(), List.of(INVULNERABILITY));
        var ai = new KnightExchange();
        assertTrue(ai.next(new PositionInspection(world, Side.RED)).isEmpty());
        var ordered = world.troops().assign(Side.RED, Set.of(second.id()), List.of(EAST));
        var drop = new Transfer(first.id(), Direction.DROP, Set.of(0));
        assertEquals(drop, ai.next(new PositionInspection(ordered, Side.RED)).orElseThrow());
        var bag = ordered.bags().drop(Side.RED, first.id(), drop.indices());
        var take = new Transfer(second.id(), Direction.PICK_UP, Set.of(0));
        assertEquals(take, ai.next(new PositionInspection(bag, Side.RED)).orElseThrow());
    }

    @Test
    void rechecksTheBagAndTheParticipantsBeforePickingUp() {
        var first = Orders.world().troops().add(TYPES.knight(), Side.RED, FIELD);
        var second = first.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var world = second.state().withBonuses(first.id(), List.of(Bonus.COMMAND_2, Bonus.COMMAND_2));
        var ai = new KnightExchange();
        assertTrue(ai.next(new PositionInspection(world, Side.RED)).isPresent());
        var bag = world.bags().drop(Side.RED, first.id(), Set.of(1));
        var gone = bag.removeUnit(second.id());
        assertEquals(new Transfer(first.id(), Direction.PICK_UP, Set.of(0)),
                ai.next(new PositionInspection(gone, Side.RED)).orElseThrow());
        assertTrue(ai.next(new PositionInspection(gone, Side.BLUE)).isEmpty());
    }
}
