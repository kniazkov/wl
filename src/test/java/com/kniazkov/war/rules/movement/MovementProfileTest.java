package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сравнивает примитивную цену и прежний OptionalInt с точным старым правилом входа. */
final class MovementProfileTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell ROAD = new Cell(12, 3);
    private static final Cell BRIDGE = new Cell(13, 3);
    private static final Cell CASTLE = new Cell(14, 3);
    private static final Cell RUIN = new Cell(16, 3);
    private static final Cell TEMPLE = new Cell(17, 3);
    private static final Cell LIBRARY = new Cell(18, 3);
    private static final Cell WATER = new Cell(20, 3);
    private static final Cell MOUNTAIN = new Cell(21, 3);

    @Test
    void spearAndOrcKeepTheLogicalBoundaryOfHills() {
        var plain = new Cell(1, 1);
        var hill = new Cell(2, 1);
        var map = new WorldMapBuilder(64).terrain(hill, Terrain.HILLS).build();
        var spear = MovementProfile.of(TYPES, TYPES.spearman());
        var orc = MovementProfile.of(TYPES, TYPES.orc());
        assertEquals(OptionalInt.of(2), spear.entryCost(map, plain));
        assertEquals(OptionalInt.of(4), spear.entryCost(map, hill));
        assertEquals(OptionalInt.of(2), orc.entryCost(map, hill));
    }

    @Test
    void everyProfileAcrossTerrainStructuresRoadWaterBridgeAndAliasesHasExactPrice() {
        var map = map();
        for (var cell : cells()) {
            for (var profile : MovementProfile.values()) {
                var old = legacy(profile, map, cell);
                assertEquals(old, profile.entryCost(map, cell));
                assertEquals(old.orElse(MovementProfile.IMPASSABLE), profile.entryPrice(map, cell));
                if (old.isPresent()) {
                    assertTrue(Set.of(1, 2, 3, 4, 6).contains(old.getAsInt()));
                }
            }
        }
        assertEquals(1, MovementProfile.SHIP.entryPrice(map, BRIDGE));
        assertEquals(1, MovementProfile.LAND.entryPrice(map, BRIDGE));
        assertEquals(MovementProfile.IMPASSABLE, MovementProfile.SHIP.entryPrice(map, RUIN));
        assertEquals(2, MovementProfile.LAND.entryPrice(map, TEMPLE));
    }

    @Test
    void uniformCostDistinguishesBlockedUnaffordableAndSignedProductExactly() {
        var map = map();
        for (var profile : MovementProfile.values()) {
            for (var cell : cells()) {
                for (int movers : List.of(0, 1, 8, Integer.MAX_VALUE, Integer.MIN_VALUE)) {
                    for (int full : List.of(-1, 0, 1, 2, 3, 4, 6, Integer.MAX_VALUE)) {
                        compare(new TravelParty.UniformPace(profile, movers, full), map, cell);
                    }
                }
            }
        }
    }

    @Test
    void allUnitTypesAndTransportAndFlightUseTheSameUniformPrice() {
        var map = map();
        var knight = unit(1, TYPES.knight()).withRemainingMovement(0);
        var flyer = unit(2, TYPES.griffin());
        var passenger = unit(3, TYPES.spearman()).withRemainingMovement(0);
        var ship = unit(4, TYPES.ship());
        var groups = new ArrayList<List<Unit>>();
        for (var type : TYPES.all()) {
            groups.add(List.of(unit(5, type)));
        }
        groups.add(List.of(knight, flyer));
        groups.add(List.of(knight, ship, passenger));
        groups.add(List.of(knight.withBonuses(List.of(Bonus.FLIGHT, Bonus.MOVEMENT)), passenger));
        groups.add(List.of(unit(6, TYPES.archer()), unit(7, TYPES.archer())));
        for (var group : groups) {
            var uniform = new TravelParty(TYPES, group).uniformPace();
            uniform.ifPresent(pace -> cells().forEach(cell -> compare(pace, map, cell)));
        }
        assertEquals(MovementProfile.FLIGHT,
                new TravelParty(TYPES, List.of(knight, flyer)).uniformPace().orElseThrow().profile());
        assertEquals(MovementProfile.SHIP,
                new TravelParty(TYPES, List.of(knight, ship, passenger)).uniformPace().orElseThrow().profile());
    }

    @Test
    void outOfBoundsRemainsAnErrorInsteadOfSilentlyBecomingImpassable() {
        var map = map();
        for (var profile : MovementProfile.values()) {
            for (var cell : List.of(new Cell(-1, 0), new Cell(0, -1), new Cell(64, 0), new Cell(0, 64))) {
                assertThrows(IndexOutOfBoundsException.class, () -> legacy(profile, map, cell));
                assertThrows(IndexOutOfBoundsException.class, () -> profile.entryCost(map, cell));
                assertThrows(IndexOutOfBoundsException.class, () -> profile.entryPrice(map, cell));
            }
        }
    }

    private static void compare(TravelParty.UniformPace pace, WorldMap map, Cell cell) {
        var old = legacy(pace.profile(), map, cell);
        int expected = old.isEmpty() ? TravelParty.UniformPace.BLOCKED
                : old.getAsInt() <= pace.full() ? old.getAsInt() * pace.movers() : TravelParty.UniformPace.UNPROVEN;
        assertEquals(expected, pace.cost(map, cell));
    }

    private static OptionalInt legacy(MovementProfile profile, WorldMap map, Cell cell) {
        if (profile == MovementProfile.SHIP) {
            return map.waterway(cell) ? OptionalInt.of(1) : OptionalInt.empty();
        }
        Terrain terrain = map.terrain(cell);
        if (map.hasRoad(cell)) {
            return OptionalInt.of(1);
        }
        if (profile == MovementProfile.FLIGHT || map.objectAt(cell).isPresent()) {
            return OptionalInt.of(2);
        }
        return oldGround(profile, terrain);
    }

    private static OptionalInt oldGround(MovementProfile profile, Terrain terrain) {
        return switch (terrain) {
            case PLAIN -> OptionalInt.of(2);
            case FOREST -> OptionalInt.of(profile == MovementProfile.ARCHER ? 3 : 6);
            case HILLS, SWAMP -> OptionalInt.of(profile == MovementProfile.ORC ? 2 : 4);
            default -> OptionalInt.empty();
        };
    }

    private static List<Cell> cells() {
        var result = new ArrayList<>(List.of(ROAD, BRIDGE, CASTLE, new Cell(15, 4), RUIN, TEMPLE, LIBRARY,
                WATER, MOUNTAIN, new Cell(0, 0), new Cell(63, 63)));
        for (var terrain : Terrain.values()) {
            result.add(new Cell(2 + terrain.ordinal(), 2));
        }
        return result;
    }

    private static WorldMap map() {
        var map = new WorldMapBuilder(64);
        for (var terrain : Terrain.values()) {
            map.terrain(new Cell(2 + terrain.ordinal(), 2), terrain);
        }
        return map.terrain(ROAD, Terrain.FOREST).road(ROAD)
                .terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE)
                .terrain(WATER, Terrain.WATER).terrain(MOUNTAIN, Terrain.MOUNTAINS)
                .terrain(RUIN, Terrain.WATER).terrain(TEMPLE, Terrain.MOUNTAINS)
                .place(new MapObject(MapObject.Type.CASTLE, CASTLE))
                .place(new MapObject(MapObject.Type.RUINS, RUIN))
                .place(new MapObject(MapObject.Type.TEMPLE, TEMPLE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY)).build();
    }

    private static Unit unit(int id, UnitType type) {
        return new Unit(new UnitId(id), type, Side.RED);
    }
}
