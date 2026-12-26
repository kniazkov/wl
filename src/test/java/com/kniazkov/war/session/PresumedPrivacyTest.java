package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.FighterKnowledge;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bag;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P14.1: предполагаемая позиция не зависит от закрытых свойств ни одной стороны. */
final class PresumedPrivacyTest {
    private static final Cell BLUE = new Cell(10, 10);
    private static final Cell RED = new Cell(12, 10);
    private static final Cell TEMPLE = new Cell(8, 8);
    private static final Cell LIBRARY = new Cell(9, 9);
    private static final Cell RUINS = new Cell(15, 15);
    private static final Cell NEUTRAL = new Cell(20, 20);

    @Test
    void privateBonusesOrdersGoldAndObserverLibraryOrBagDoNotChangeTheProjection() {
        var fixture = fixture();
        var firstGame = Orders.start(fixture.world());
        var before = firstGame.snapshot();
        var first = model(firstGame);
        var modified = privateChanges(firstGame.world(), fixture);
        var changedGame = firstGame.pickups().afterEvent(Side.RED, modified, List.of());
        var changedSnapshot = changedGame.snapshot();
        var second = model(changedGame);
        assertNotEquals(graph(firstGame).facts(), graph(changedGame).facts());
        assertEquals(first, second);
        assertEquals(first.board(), second.board());
        assertEquals(first.inspection(), second.inspection());
        assertEquals(first, model(firstGame));
        assertEquals(before, firstGame.snapshot());
        assertEquals(changedSnapshot, changedGame.snapshot());
        assertTrue(first.knownGold().isEmpty());
        assertTrue(first.knownOrders().isEmpty());
        assertTrue(first.knownLibrary().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> first.inspection().gold());
        assertThrows(UnsupportedOperationException.class, () -> first.inspection().ownCastle(Orders.HOME));
        assertTrue(first.castles().get(Orders.HOME).order().isEmpty());
        assertTrue(first.castles().get(Orders.ENEMY).tax().isEmpty());
        assertEquals(BagInspectionView.HIDDEN, first.inspection().bag(BLUE));
        assertEquals(RuinsInspectionView.UNKNOWN, first.inspection().ruins(RUINS).orElseThrow());
        first.roster().stacks().values().stream().flatMap(List::stream).forEach(fighter -> {
            assertEquals(FighterKnowledge.UNKNOWN, fighter.knowledge());
            assertTrue(fighter.model().bonuses().isEmpty());
            assertEquals(fighter.model().type().strength(), fighter.model().strength());
            assertEquals(fighter.model().type().movement(), fighter.model().remainingMovement());
        });
    }

    @Test
    void publicGeometryOwnersWallsTypesAndStableReferencesAreRetained() {
        var fixture = fixture();
        var model = model(Orders.start(fixture.world()));
        assertEquals(Terrain.FOREST, model.map().terrain(new Cell(17, 17)));
        assertEquals(Owner.NEUTRAL, model.ownerAt(new Cell(21, 21)).orElseThrow());
        assertEquals(3, model.castles().get(NEUTRAL).walls());
        assertEquals(List.of(TYPES.spearman(), TYPES.griffin()), model.castles().get(NEUTRAL).products());
        assertEquals(1, model.board().units(new Cell(21, 21)).size());
        assertEquals(2, model.inspection().ownStack(RED).orElseThrow().units().size());
        var icons = model.roster().stack(RED).stream().map(fighter -> fighter.reference()).toList();
        assertEquals(List.of(new FighterRef.Visible(RED, 0, TYPES.spearman()),
                new FighterRef.Visible(RED, 1, TYPES.knight())), icons);
        assertTrue(model.roster().local(new FighterRef.Own(fixture.blueFirst())).isPresent());
        assertTrue(model.roster().local(new FighterRef.Own(fixture.blueSecond())).isPresent());
        assertTrue(model.roster().local(new FighterRef.Own(fixture.redHero())).isEmpty());
        model.roster().identities().forEach((id, ref) -> assertEquals(id, model.roster().local(ref).orElseThrow()));
        assertTrue(model.castles().get(NEUTRAL).order().orElseThrow().isEmpty());
        assertFalse(model.castles().get(Orders.HOME).order().isPresent());
        assertThrows(UnsupportedOperationException.class, () -> model.roster().identities().clear());
        assertThrows(UnsupportedOperationException.class, () -> model.roster().stack(RED).clear());
    }

    @Test
    void formerCastleTaxKnownToObserverIsKnownToCurrentOwnerButOtherTaxStaysUnknown() {
        var world = Orders.world().withCastleOwner(Orders.HOME, Side.BLUE).withCastleOwner(Orders.HOME, Side.RED);
        var model = model(Orders.start(world));
        var own = model.castles().get(Orders.HOME);
        assertEquals(35, own.tax().orElseThrow());
        assertTrue(own.order().isEmpty());
        var other = model.castles().get(Orders.ENEMY);
        assertTrue(other.tax().isEmpty());
        assertEquals(35, other.estimatedTax());
    }

    @Test
    void privateTaxesAndForeignPermanentNumbersDoNotBecomePublicFacts() {
        var map = Orders.map().build();
        var first = taxVariant(map, 30, 40, false);
        var second = taxVariant(map, 40, 30, true);
        var firstGame = Orders.start(first);
        var secondGame = Orders.start(second);
        assertEquals(model(firstGame), model(secondGame));
        // Источник не получает и приватное зерно партии; характер пока не представлен в состоянии.
        var otherSeed = GameState.start(first, Side.RED, 99);
        var initial = GameState.start(first, Side.RED, 17);
        assertNotEquals(initial.snapshot().random(), otherSeed.snapshot().random());
        assertEquals(model(initial), model(otherSeed));
    }

    private static WorldState taxVariant(WorldMap map, int redTax, int blueTax, boolean reverse) {
        var red = new CastleSpec(redTax, List.of(TYPES.spearman()));
        var blue = new CastleSpec(blueTax, List.of(TYPES.spearman()));
        var world = new WorldState(map, Map.of(Orders.HOME, CastleState.starting(red, Side.RED),
                Orders.ENEMY, CastleState.starting(blue, Side.BLUE)));
        var observer = world.troops().add(TYPES.knight(), Side.BLUE, BLUE);
        var first = observer.state().troops().add(reverse ? TYPES.knight() : TYPES.spearman(), Side.RED, RED);
        return first.state().troops().add(reverse ? TYPES.spearman() : TYPES.knight(), Side.RED, RED).state();
    }

    private static Fixture fixture() {
        var map = Orders.map().place(new MapObject(MapObject.Type.TEMPLE, TEMPLE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY))
                .place(new MapObject(MapObject.Type.RUINS, RUINS))
                .place(new MapObject(MapObject.Type.CASTLE, NEUTRAL))
                .terrain(new Cell(17, 17), Terrain.FOREST).build();
        var towns = new HashMap<>(Orders.castles());
        towns.put(NEUTRAL, CastleState.neutral(new CastleSpec(33, List.of(TYPES.spearman(), TYPES.griffin())), 3));
        var world = new WorldState(map, towns, Map.of(RUINS, new RuinsSpec(TYPES.dragon(), new GoldReward(2700))));
        var first = world.troops().add(TYPES.knight(), Side.BLUE, BLUE);
        var second = first.state().troops().add(TYPES.knight(), Side.BLUE, BLUE);
        var spear = second.state().troops().add(TYPES.spearman(), Side.RED, RED);
        var hero = spear.state().troops().add(TYPES.knight(), Side.RED, RED);
        var guard = hero.state().troops().add(TYPES.spearman(), Owner.NEUTRAL, NEUTRAL);
        return new Fixture(privateSites(guard.state(), false), first.id(), second.id(), hero.id());
    }

    private static WorldState privateChanges(WorldState world, Fixture fixture) {
        var changed = world.withBonuses(fixture.blueFirst(), List.of(Bonus.COMMAND_4))
                .withBonuses(fixture.redHero(), List.of(Bonus.FLIGHT, Bonus.MOVEMENT))
                .withRemainingMovement(fixture.blueSecond(), 0).withRemainingMovement(fixture.redHero(), 1)
                .withTempleVisited(fixture.blueFirst(), TEMPLE).withTempleVisited(fixture.redHero(), TEMPLE)
                .economy().credit(Side.RED, 999).economy().credit(Side.BLUE, 800)
                .castles().order(Side.RED, Orders.HOME, TYPES.spearman())
                .castles().order(Side.BLUE, Orders.ENEMY, TYPES.catapult())
                .troops().assign(Side.RED, Set.of(fixture.redHero()), List.of(new Cell(13, 10)))
                .troops().assign(Side.BLUE, Set.of(fixture.blueSecond()), List.of(new Cell(9, 10)));
        return privateSites(changed, true);
    }

    private static WorldState privateSites(WorldState world, boolean modified) {
        var saved = world.snapshot();
        var bags = Map.of(BLUE, new Bag(List.of(modified ? Bonus.FLIGHT : Bonus.COMMAND_1)));
        var updated = new WorldSnapshot(saved.rules(), saved.nextUnitId(), saved.ruins(), saved.units(),
                saved.deployment(), saved.orders(), modified ? Set.of(Side.BLUE) : Set.of(), bags, saved.economies());
        return WorldState.restore(world.map(), updated);
    }

    private static PositionGraph graph(GameState game) {
        return new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE));
    }

    private static PresumedPosition model(GameState game) {
        return PresumedPosition.from(graph(game), Side.RED);
    }

    private record Fixture(WorldState world, UnitId blueFirst, UnitId blueSecond, UnitId redHero) {
    }
}
