package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.bonus.Bag;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal;
import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.engine.state.DeploymentRestorer;
import com.kniazkov.war.engine.state.MovementOrders;
import com.kniazkov.war.engine.state.RuinsState;
import com.kniazkov.war.engine.state.UnitRegistry;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.io.IOException;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;

/** Меняющаяся часть мира. Порядок строя сохраняем, индексы восстанавливает ядро. */
record WorldCodec(MapData data) {
    void write(SaveOutput out, WorldSnapshot world) throws IOException {
        if (world.rules() != data.rules() || !data.ruins().equals(world.ruins().specs())) {
            throw new IOException("Снимок не соответствует карте партии");
        }
        out.id(world.nextUnitId());
        out.set(world.takenRuins(), Cell.ROW_ORDER, out::cell);
        out.set(world.libraryAccess(), Comparator.naturalOrder(), out::code);
        out.map(world.bags(), Cell.ROW_ORDER, out::cell, bag -> out.list(bag.bonuses(), out::code));
        out.sides(world.economies(), economy -> {
            out.writeLong(economy.gold());
            out.writeBoolean(economy.productionBlocked());
        });
        var deployment = world.deployment();
        for (var site : data.map().objects(MapObject.Type.CASTLE)) {
            var castle = deployment.castle(site.origin());
            if (!castle.spec().equals(data.castles().get(site.origin()))) {
                throw new IOException("Изменилось описание замка " + site.origin());
            }
            writeCastle(out, castle);
        }
        var captures = new EnumMap<Side, List<Cell>>(Side.class);
        deployment.castleOwners().forEach(side -> captures.put(side, deployment.castlesInCaptureOrder(side)));
        out.sides(captures, cells -> out.list(cells, out::cell));
        out.list(world.units().stream().toList(), unit -> writeUnit(out, unit));
        out.list(deployment.stackMarkers(), marker -> {
            out.cell(marker.origin());
            out.list(deployment.at(marker.origin()).orElseThrow().members(), out::id);
        });
        var counters = new EnumMap<Side, Long>(Side.class);
        for (Side side : Side.values()) {
            counters.put(side, world.orders().lastSequence(side));
        }
        out.sides(counters, out::writeLong);
        out.list(world.orders().queue(), order -> writeOrder(out, order));
    }

    WorldSnapshot read(SaveInput in) throws IOException {
        var next = in.id();
        var ruins = new RuinsState(data.ruins(), in.set(data.ruins().size(), in::cell));
        var readers = in.set(Side.values().length, () -> in.code(Side.class));
        var bags = in.map(SaveInput.CELLS, in::cell,
                () -> new Bag(in.list(SaveInput.UNITS, () -> in.code(Bonus.class))));
        var accounts = in.sides(() -> new SideEconomy(in.readLong(), in.flag()));
        var castles = new HashMap<Cell, CastleState>();
        for (var site : data.map().objects(MapObject.Type.CASTLE)) {
            castles.put(site.origin(), readCastle(in, data.castles().get(site.origin())));
        }
        var captures = in.sides(() -> in.list(castles.size(), in::cell));
        var saved = in.list(SaveInput.UNITS, () -> readUnit(in));
        var units = UnitRegistry.restore(saved);
        var stacks = in.map(SaveInput.CELLS, in::cell, () -> in.list(UnitStack.CASTLE_LIMIT, in::id));
        var deployment = DeploymentRestorer.restore(units, stacks, castles, captures);
        var counters = in.sides(in::readLong);
        var orders = MovementOrders.restore(in.list(saved.size(), () -> readOrder(in)), counters);
        return new WorldSnapshot(data.rules(), next, ruins, units, deployment, orders, readers, bags, accounts);
    }

    private static void writeCastle(SaveOutput out, CastleState castle) throws IOException {
        out.owner(castle.owner());
        out.writeInt(castle.fortification());
        out.writeInt(castle.lastUpgradeRound());
        out.optional(castle.order(), order -> {
            out.type(order.type());
            out.writeInt(order.spentRounds());
            out.writeInt(order.remainingRounds());
        });
        out.writeInt(castle.lastProductionRound());
        out.set(castle.knownTo(), Comparator.naturalOrder(), out::code);
    }

    private CastleState readCastle(SaveInput in, CastleSpec spec) throws IOException {
        return new CastleState(spec, in.owner(), in.readInt(), in.readInt(),
                in.optional(() -> new ProductionOrder(in.type(data.rules()), in.readInt(), in.readInt())),
                in.readInt(), in.set(Side.values().length, () -> in.code(Side.class)));
    }

    private static void writeUnit(SaveOutput out, Unit unit) throws IOException {
        out.id(unit.id());
        out.type(unit.type());
        out.owner(unit.owner());
        out.writeInt(unit.remainingMovement());
        out.set(unit.temples(), Cell.ROW_ORDER, out::cell);
        out.list(unit.bonuses(), out::code);
    }

    private Unit readUnit(SaveInput in) throws IOException {
        return new Unit(in.id(), in.type(data.rules()), in.owner(), in.readInt(),
                in.set(SaveInput.CELLS, in::cell), in.list(SaveInput.UNITS, () -> in.code(Bonus.class)));
    }

    private static void writeOrder(SaveOutput out, MoveOrder order) throws IOException {
        out.writeLong(order.sequence());
        out.code(order.issuer());
        out.set(order.members(), Comparator.naturalOrder(), out::id);
        out.list(order.route(), out::cell);
        out.writeInt(order.cursor());
        out.code(order.goal().kind());
        out.optional(order.goal().pursued(), out::id);
        out.writeBoolean(order.goal().awaiting());
    }

    private static MoveOrder readOrder(SaveInput in) throws IOException {
        return new MoveOrder(in.readLong(), in.code(Side.class), in.set(UnitStack.FIELD_LIMIT, in::id),
                in.list(SaveInput.CELLS, in::cell), in.readInt(),
                new OrderGoal(in.code(OrderGoal.Kind.class), in.optional(in::id), in.flag()));
    }
}
