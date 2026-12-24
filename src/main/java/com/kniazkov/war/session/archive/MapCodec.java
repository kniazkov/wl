package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.RuinsReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Формат первой версии карты. Коды местности и объектов закреплены независимо от порядка в enum. */
final class MapCodec {
    private static final List<Terrain> TERRAIN = List.of(Terrain.PLAIN, Terrain.FOREST, Terrain.HILLS,
            Terrain.SWAMP, Terrain.MOUNTAINS, Terrain.WATER, Terrain.RIVER);
    private static final List<MapObject.Type> OBJECTS = List.of(MapObject.Type.CASTLE, MapObject.Type.RUINS,
            MapObject.Type.TEMPLE, MapObject.Type.LIBRARY);
    private static final int ROAD = 8;
    private static final int BRIDGE = 16;

    private MapCodec() {
    }

    static void write(SaveOutput out, MapData data) throws IOException {
        var map = data.map();
        out.writeInt(map.size());
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                out.writeByte(tile(map, new Cell(x, y)));
            }
        }
        for (var castle : map.objects(MapObject.Type.CASTLE)) {
            var exits = map.shipExits(castle.origin());
            out.optional(exits.stream().findFirst(), out::cell);
            CastleSpec spec = data.castles().get(castle.origin());
            out.writeInt(spec.tax());
            out.list(spec.products(), out::type);
            out.optional(spec.initialArtifact(), out::code);
        }
        for (var site : map.objects(MapObject.Type.RUINS)) {
            var spec = data.ruins().get(site.origin());
            out.type(spec.guard());
            writeReward(out, spec.reward());
        }
    }

    private static int tile(WorldMap map, Cell cell) throws IOException {
        int terrain = TERRAIN.indexOf(map.terrain(cell));
        var site = map.objectById(cell);
        int object = site.map(value -> OBJECTS.indexOf(value.type()) + 1).orElse(0);
        if (terrain < 0 || site.isPresent() && object == 0) {
            throw new IOException("Неизвестный вид клетки " + cell);
        }
        return terrain | (map.hasRoad(cell) ? ROAD : 0) | (map.hasBridge(cell) ? BRIDGE : 0) | (object << 5);
    }

    private static void writeReward(SaveOutput out, RuinsReward reward) throws IOException {
        switch (reward) {
            case GoldReward(int amount) -> {
                out.writeByte(1);
                out.writeInt(amount);
            }
            case BonusReward(var bonus) -> {
                out.writeByte(2);
                out.code(bonus);
            }
            case UnitsReward(var type, int count) -> {
                out.writeByte(3);
                out.type(type);
                out.writeInt(count);
            }
        }
    }

    static MapData read(SaveInput in, GameRules rules) throws IOException {
        int size = in.readInt();
        var builder = new WorldMapBuilder(size);
        var castles = new ArrayList<Cell>();
        var ruins = new ArrayList<Cell>();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                Cell cell = new Cell(x, y);
                int tile = in.readUnsignedByte();
                readTerrain(builder, cell, tile);
                if (tile >>> 5 != 0) {
                    var type = OBJECTS.get((tile >>> 5) - 1);
                    builder.place(new MapObject(type, cell));
                    if (type == MapObject.Type.CASTLE) {
                        castles.add(cell);
                    } else if (type == MapObject.Type.RUINS) {
                        ruins.add(cell);
                    }
                }
            }
        }
        var specs = new HashMap<Cell, CastleSpec>();
        for (Cell cell : castles) {
            in.optional(in::cell).ifPresent(outlet -> builder.shipOutlet(cell, outlet));
            specs.put(cell, new CastleSpec(in.readInt(), in.list(4, () -> in.type(rules)),
                    in.optional(() -> in.code(Bonus.class))));
        }
        var sites = new HashMap<Cell, RuinsSpec>();
        for (Cell cell : ruins) {
            sites.put(cell, new RuinsSpec(in.type(rules), readReward(in, rules)));
        }
        return new MapData(builder.build(), rules, specs, sites);
    }

    private static void readTerrain(WorldMapBuilder builder, Cell cell, int tile) throws IOException {
        builder.terrain(cell, TERRAIN.get(tile & 7));
        if ((tile & BRIDGE) != 0) {
            if ((tile & ROAD) == 0) {
                throw new IOException("Мост без дороги " + cell);
            }
            builder.bridge(cell);
        } else if ((tile & ROAD) != 0) {
            builder.road(cell);
        }
    }

    private static RuinsReward readReward(SaveInput in, GameRules rules) throws IOException {
        return switch (in.readUnsignedByte()) {
            case 1 -> new GoldReward(in.readInt());
            case 2 -> new BonusReward(in.code(Bonus.class));
            case 3 -> new UnitsReward(in.type(rules), in.readInt());
            default -> throw new IOException("Неизвестный вид награды");
        };
    }
}
