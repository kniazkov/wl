package com.kniazkov.war.session;

import com.kniazkov.war.ai.offense.OffensiveCatalogPass;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** P14: структурный набор до проверки маршрутов, включая отсечённые варианты. */
final class OffensiveCatalogTest {
    private static final Cell NEUTRAL = new Cell(15, 15);
    private static final Cell GREEN = new Cell(40, 40);
    private static final Cell GREEN_SECOND = new Cell(45, 45);
    private static final Cell BLUE_SECOND = new Cell(32, 32);
    private static final Cell HOSTILE_FIELD = new Cell(12, 10);
    private static final Cell SEA = new Cell(50, 50);

    @Test
    void allPublicHostileCellsAndMandatoryCastleCandidatesAreCanonical() {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, NEUTRAL))
                .place(new MapObject(MapObject.Type.CASTLE, GREEN))
                .place(new MapObject(MapObject.Type.CASTLE, GREEN_SECOND))
                .place(new MapObject(MapObject.Type.CASTLE, BLUE_SECOND)).build();
        var castles = new HashMap<>(Orders.castles());
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        castles.put(NEUTRAL, CastleState.neutral(spec, 1));
        castles.put(GREEN, CastleState.starting(spec, Side.GREEN));
        castles.put(GREEN_SECOND, CastleState.starting(spec, Side.GREEN));
        castles.put(BLUE_SECOND, CastleState.starting(spec, Side.BLUE));
        var world = new WorldState(map, castles);
        var red = world.troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var blue = red.state().troops().add(TYPES.spearman(), Side.BLUE, HOSTILE_FIELD);
        var game = Orders.start(blue.state());
        var catalog = OffensiveCatalogPass.INSTANCE.analyze(StrikeSeriesTest.model(game));
        assertEquals(List.of(Orders.ENEMY, BLUE_SECOND, HOSTILE_FIELD, NEUTRAL, GREEN, GREEN_SECOND),
                catalog.targets().stream().map(target -> target.cell()).toList());
        assertEquals(List.of(Orders.ENEMY, BLUE_SECOND), catalog.targets().stream()
                .filter(target -> target.required()).map(target -> target.cell()).toList());
        assertEquals(Owner.NEUTRAL, catalog.targets().get(3).owner());
        assertFalse(catalog.targets().get(2).castle());
        assertEquals(List.of(Orders.FIELD), catalog.stacks().stream().map(stack -> stack.origin()).toList());
        var last = blue.state().withCastleOwner(GREEN_SECOND, Side.RED);
        assertTrue(OffensiveCatalogPass.INSTANCE.analyze(StrikeSeriesTest.model(Orders.start(last))).targets()
                .stream().anyMatch(target -> target.cell().equals(GREEN) && target.required()));
    }

    @Test
    void smallStacksHaveEverySubsetIncludingShipAndPassengers() {
        var map = Orders.map().terrain(SEA, Terrain.WATER).build();
        var world = new WorldState(map, Orders.castles());
        for (var type : List.of(TYPES.ship(), TYPES.knight(), TYPES.spearman())) {
            world = world.troops().add(type, Side.RED, SEA).state();
        }
        world = add(world, Orders.FIELD, Collections.nCopies(8, TYPES.griffin()));
        var catalog = OffensiveCatalogPass.INSTANCE.analyze(StrikeSeriesTest.model(Orders.start(world)));
        assertEquals(List.of(255, 7), catalog.stacks().stream().map(stack -> stack.groups().size()).toList());
        assertEquals(0, catalog.omittedGroups());
        assertEquals(8, catalog.stacks().getFirst().groups().stream()
                .mapToInt(group -> group.members().size()).max().orElseThrow());
        assertEquals(3, catalog.stacks().getLast().groups().stream()
                .mapToInt(group -> group.members().size()).max().orElseThrow());
    }

    @Test
    void fullGarrisonHasAllSinglesPairsAndLargeMixedGroupsButReportsExactOmissions() {
        var game = Orders.start(garrison(false));
        var before = game.snapshot();
        var model = StrikeSeriesTest.model(game);
        var first = OffensiveCatalogPass.INSTANCE.analyze(model);
        var groups = first.stacks().getFirst();
        assertEquals(OffensiveCatalogPass.GROUP_LIMIT, groups.groups().size());
        assertEquals(32, groups.groups().stream().filter(group -> group.members().size() == 1).count());
        assertEquals(496, groups.groups().stream().filter(group -> group.members().size() == 2).count());
        assertEquals(15_033_172L, groups.total());
        assertEquals(groups.total() - groups.groups().size(), first.omittedGroups());
        for (var ref : StrikeSeriesTest.refs(model, Orders.HOME)) {
            assertTrue(groups.groups().stream().anyMatch(group -> group.members().size() == 8
                    && group.members().contains(ref)));
        }
        assertEquals(first, OffensiveCatalogPass.INSTANCE.analyze(
                StrikeSeriesTest.model(Orders.start(garrison(true)))));
        assertEquals(first, OffensiveCatalogPass.INSTANCE.analyze(model));
        assertEquals(before, game.snapshot());
        assertThrows(UnsupportedOperationException.class, () -> groups.groups().clear());
        assertThrows(UnsupportedOperationException.class, () -> groups.groups().getFirst().members().clear());
    }

    @Test
    void hiddenSkillsAndSpentPointsDoNotChangeCatalogAndRealSelectionWorks() {
        var world = garrison(false);
        var game = Orders.start(world);
        var model = StrikeSeriesTest.model(game);
        var catalog = OffensiveCatalogPass.INSTANCE.analyze(model);
        var knight = world.troops().stackAt(Orders.HOME).orElseThrow().members().stream()
                .filter(id -> world.unit(id).orElseThrow().type() == TYPES.knight()).findFirst().orElseThrow();
        var changed = game.world().withBonuses(knight, List.of(Bonus.FLIGHT))
                .withRemainingMovement(knight, 0).economy().credit(Side.RED, 999);
        assertEquals(catalog, OffensiveCatalogPass.INSTANCE.analyze(StrikeSeriesTest.model(
                game.pickups().afterEvent(Side.RED, changed, List.of()))));
        // Канонические ссылки на восемь выбранных значков сопоставляем реальным воинам
        // по открытым типам. Приказ проверяет общая модель игры.
        var group = catalog.stacks().getFirst().groups().stream()
                .filter(item -> item.members().size() == 8).findFirst().orElseThrow();
        var available = new ArrayList<>(world.troops().stackAt(Orders.HOME).orElseThrow().members());
        var ids = group.members().stream().sorted(FighterRef.ORDER).map(ref -> {
            var type = ((FighterRef.Visible) ref).type();
            var id = available.stream().filter(candidate -> world.unit(candidate).orElseThrow().type() == type)
                    .findFirst().orElseThrow();
            available.remove(id);
            return id;
        }).toArray(com.kniazkov.war.core.unit.UnitId[]::new);
        var after = Orders.apply(game, Orders.to(new Cell(5, 3), ids));
        assertEquals(Set.of(ids), Set.copyOf(after.world().troops().stackAt(new Cell(5, 3)).orElseThrow().members()));
    }

    private static WorldState garrison(boolean reverse) {
        var types = new ArrayList<UnitType>();
        for (var type : List.of(TYPES.knight(), TYPES.griffin(), TYPES.pegasus(), TYPES.spearman())) {
            types.addAll(Collections.nCopies(8, type));
        }
        if (reverse) {
            Collections.reverse(types);
        }
        return add(Orders.world(), Orders.HOME, types);
    }

    private static WorldState add(WorldState world, Cell cell, List<UnitType> types) {
        var result = world;
        for (var type : types) {
            result = result.troops().add(type, Side.RED, cell).state();
        }
        return result;
    }
}
