package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сосредоточение сил перед штурмом и проверка решения по фактическому составу. */
final class BreakthroughTest {
    private static final Cell LEAD = new Cell(25, 26);
    private static final Cell REAR = new Cell(27, 34);

    @Test
    void oneDragonLeavesAMixedStackAndAnEightStrongCompanyAttacksNextRound() {
        var world = position();
        var game = Orders.start(world);
        for (int i = 1; i <= 3; i++) {
            assertTrue(action(game, Set.of()).isEmpty());
            game = next(game);
        }
        var support = action(game, Set.of()).orElseThrow();
        var transfer = assertInstanceOf(FieldCommand.MoveTo.class, support.command());
        assertEquals(LEAD, transfer.target());
        assertEquals(1, transfer.units().size());
        var id = transfer.units().iterator().next();
        assertEquals(TYPES.dragon(), view(game).inspection().ownUnit(id).orElseThrow().unit().type());
        var joined = Orders.apply(game, transfer);
        var army = view(joined).inspection();
        assertEquals(4, army.ownStack(REAR).orElseThrow().units().size());
        assertEquals(8, army.ownStack(LEAD).orElseThrow().units().size());
        assertEquals(8, support.members().size());
        assertTrue(action(joined, support.members()).isEmpty());
        var ready = next(joined);
        var attack = assertInstanceOf(FieldCommand.MoveTo.class, action(ready, Set.of()).orElseThrow().command());
        assertEquals(ENEMY, attack.target());
        assertEquals(support.members(), attack.units());
        var waiting = Orders.apply(ready, attack);
        var graph = new PositionGraph(view(waiting));
        var order = graph.facts().ownOrders().getFirst();
        var ai = new Tactics(new DistanceAtlas(ready.world().map(), 2), attack.units(), graph);
        assertEquals(FieldCommand.Go.INSTANCE, ai.confirm(graph.facts(), order).command());
        Orders.apply(waiting, FieldCommand.Go.INSTANCE);
    }

    @Test
    void cancelsTheAttackIfANewGarrisonLeavesNoChance() {
        var game = fourth(position());
        var attack = Orders.to(ENEMY, view(game).inspection().ownStack(LEAD).orElseThrow().units().stream()
                .map(unit -> unit.id()).toArray(UnitId[]::new));
        var waiting = Orders.apply(game, attack);
        var changed = add(waiting.world(), Side.BLUE, ENEMY, TYPES.dragon(), 12);
        var updated = waiting.pickups().afterEvent(Side.RED, changed, List.of());
        var graph = new PositionGraph(view(updated));
        var order = graph.facts().ownOrders().getFirst();
        var ai = new Tactics(new DistanceAtlas(changed.map(), 2), attack.units(), graph);
        var command = ai.confirm(graph.facts(), order).command();
        assertEquals(new CancelOrder(attack.units()), command);
        Orders.apply(updated, command);
    }

    @Test
    void evenAProlongedSiegeCannotJustifyACompletelyFutileAttack() {
        var world = add(Orders.world(), Side.RED, LEAD, TYPES.spearman(), 8);
        var game = fourth(add(world, Side.BLUE, ENEMY, TYPES.dragon(), 8));
        assertFalse(view(game).sieges().isEmpty());
        assertTrue(action(game, Set.of()).isEmpty());
    }

    @Test
    void changesTheDecisionAfterThreeFullRoundsEvenWithoutARepulsedAttack() {
        var towns = new HashMap<>(Orders.castles());
        towns.put(ENEMY, CastleState.neutral(towns.get(ENEMY).spec(), 5));
        var world = new WorldState(Orders.map().build(), towns).withCastleOwner(ENEMY, Side.BLUE);
        world = add(world, Side.BLUE, ENEMY, TYPES.dragon(), 1);
        var game = Orders.start(add(world, Side.RED, LEAD, TYPES.heavyInfantry(), 7));
        for (int i = 0; i < 3; i++) {
            assertTrue(action(game, Set.of()).isEmpty());
            game = next(game);
        }
        var attack = assertInstanceOf(FieldCommand.MoveTo.class, action(game, Set.of()).orElseThrow().command());
        assertEquals(ENEMY, attack.target());
        var waiting = Orders.apply(game, attack);
        var graph = new PositionGraph(view(waiting));
        var order = graph.facts().ownOrders().getFirst();
        var ai = new Tactics(new DistanceAtlas(world.map(), 2), attack.units(), graph);
        assertEquals(FieldCommand.Go.INSTANCE, ai.confirm(graph.facts(), order).command());
        Orders.apply(waiting, FieldCommand.Go.INSTANCE);
    }

    @Test
    void canGatherOutsideTheContactRadiusWhenTheLastCastleBlocksBothDetachments() {
        var base = new Cell(16, 28);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, base));
        var towns = new HashMap<>(Orders.castles());
        towns.put(base, towns.get(Orders.HOME));
        var world = new WorldState(map.build(), towns);
        world = add(world, Side.BLUE, ENEMY, TYPES.heavyInfantry(), 8);
        world = add(world, Side.RED, base, TYPES.giant(), 4);
        world = add(world, Side.RED, Orders.HOME, TYPES.giant(), 4);
        var game = Orders.start(world);
        assertTrue(view(game).sieges().isEmpty());
        var move = assertInstanceOf(FieldCommand.MoveTo.class, action(game, Set.of()).orElseThrow().command());
        assertEquals(base, move.target());
        assertEquals(4, move.units().size());
        var after = Orders.apply(game, move);
        assertEquals(base, view(after).inspection().ownOrders().getFirst().order().destination());
    }

    @Test
    void twoRemainingEnemyCastlesAreNotValuedAsAnImmediateVictory() {
        var other = new Cell(61, 58);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, other));
        var towns = new HashMap<>(Orders.castles());
        towns.put(other, towns.get(ENEMY));
        towns.put(ENEMY, CastleState.neutral(towns.get(ENEMY).spec(), 5));
        var world = new WorldState(map.build(), towns).withCastleOwner(ENEMY, Side.BLUE);
        world = add(add(world, Side.BLUE, other, TYPES.dragon(), 8), Side.BLUE, ENEMY, TYPES.dragon(), 1);
        var game = fourth(add(world, Side.RED, LEAD, TYPES.heavyInfantry(), 7));
        assertTrue(action(game, Set.of()).isEmpty());
    }

    private WorldState position() {
        var towns = new HashMap<>(Orders.castles());
        towns.put(ENEMY, CastleState.neutral(towns.get(ENEMY).spec(), 4));
        var world = new WorldState(Orders.map().build(), towns).withCastleOwner(ENEMY, Side.BLUE);
        world = add(world, Side.BLUE, ENEMY, TYPES.archer(), 13);
        world = add(world, Side.BLUE, ENEMY, TYPES.minotaur(), 2);
        world = add(world, Side.RED, LEAD, TYPES.giant(), 3);
        world = add(world, Side.RED, LEAD, TYPES.devil(), 2);
        world = add(world, Side.RED, LEAD, TYPES.demon(), 2);
        world = add(world, Side.RED, REAR, TYPES.dragon(), 2);
        return add(world, Side.RED, REAR, TYPES.archer(), 3);
    }

    private WorldState add(WorldState world, Side owner, Cell cell, UnitType type, int count) {
        var updated = world;
        for (int n = 0; n < count; n++) {
            updated = updated.troops().add(type, owner, cell).state();
        }
        return updated;
    }

    private Optional<Tactics.Action> action(GameState game, Set<UnitId> busy) {
        var player = new PositionGraph(view(game));
        return new Tactics(new DistanceAtlas(game.world().map(), 4), busy, player).analyze(player.facts());
    }

    private GameState fourth(WorldState world) {
        return next(next(next(Orders.start(world))));
    }

    private GameState next(GameState game) {
        var blue = Orders.apply(game, EndTurn.INSTANCE);
        return Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
    }
}
