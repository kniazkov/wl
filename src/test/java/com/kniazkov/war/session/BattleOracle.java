package com.kniazkov.war.session;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.combat.Battle;
import com.kniazkov.war.engine.movement.Board;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.BattleDistribution;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleOutcome;
import com.kniazkov.war.rules.combat.BattleScenario;
import com.kniazkov.war.rules.combat.BattleTarget;
import com.kniazkov.war.rules.combat.PlacedFighter;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимый перебор реального ядра: все равновероятные последовательности бросков. */
final class BattleOracle {
    private BattleOracle() {
    }

    static BattleScenario scenario(WorldState world, Cell origin, Cell target, Set<UnitId> selected) {
        var board = new Board(world);
        var owner = world.troops().ownerAt(target).orElseThrow();
        var walls = board.castle(target)
                ? OptionalInt.of(world.castles().at(target).fortification()) : OptionalInt.empty();
        boolean last = board.castle(target) && owner instanceof Side side
                && world.snapshot().deployment().castlesOf(side).size() == 1;
        return new BattleScenario(board, Side.RED, origin, selected, new BattleTarget(target, owner, walls, last));
    }

    static BattleDistribution compare(WorldState world, Cell origin, Cell target, Set<UnitId> selected, int maxDuels) {
        var before = world.snapshot();
        var distribution = BattleEstimate.distribute(scenario(world, origin, target, selected));
        var forecast = new HashMap<Signature, BigDecimal>();
        distribution.branches().forEach(branch -> forecast.merge(signature(branch.outcome()), branch.probability(),
                BigDecimal::add));
        var participants = new HashSet<UnitId>();
        for (var cell : Set.of(origin, target)) {
            new Board(world).units(cell).forEach(unit -> participants.add(unit.id()));
        }
        var observed = enumerate(world, target, selected, maxDuels, participants);
        assertEquals(forecast.keySet(), observed.keySet());
        forecast.forEach((signature, probability) -> assertEquals(0, probability.compareTo(observed.get(signature))));
        assertEquals(before, world.snapshot());
        assertEquals(distribution, BattleEstimate.distribute(scenario(world, origin, target, selected)));
        return distribution;
    }

    private static Map<Signature, BigDecimal> enumerate(WorldState world, Cell target, Set<UnitId> selected,
                                                         int maxDuels, Set<UnitId> participants) {
        int count = (int) Math.pow(25, maxDuels);
        var pair = BigDecimal.ONE.divide(BigDecimal.valueOf(count));
        var result = new HashMap<Signature, BigDecimal>();
        for (int index = 0; index < count; index++) {
            var rolls = new Rolls(index, maxDuels * 2);
            var attack = Detachment.select(world, Side.RED, selected).orElseThrow();
            var actual = new Battle(attack, target).resolve(rolls);
            int duels = actual.fight().map(fight -> fight.duels().size()).orElse(0);
            assertEquals(2 * duels, rolls.used());
            assertTrue(duels <= maxDuels);
            result.merge(signature(actual.world(), target, participants, duels), pair, BigDecimal::add);
        }
        return result;
    }

    private static Signature signature(BattleOutcome outcome) {
        var survivors = outcome.survivors().stream().collect(Collectors.toMap(item -> item.unit().id(), item -> item));
        var dead = outcome.casualties().stream().map(item -> item.unit().id()).collect(Collectors.toSet());
        return new Signature(outcome.owner(), outcome.walls(), survivors, dead, outcome.duels());
    }

    private static Signature signature(WorldState world, Cell target, Set<UnitId> participants, int duels) {
        var survivors = new HashMap<UnitId, PlacedFighter>();
        var dead = new HashSet<UnitId>();
        for (var id : participants) {
            var unit = world.unit(id);
            if (unit.isPresent()) {
                survivors.put(id, new PlacedFighter(unit.orElseThrow(), world.troops().location(id).orElseThrow()));
            } else {
                dead.add(id);
            }
        }
        var walls = new Board(world).castle(target)
                ? OptionalInt.of(world.castles().at(target).fortification()) : OptionalInt.empty();
        return new Signature(world.troops().ownerAt(target), walls, survivors, dead, duels);
    }

    static void equal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private record Signature(Optional<Owner> owner, OptionalInt walls, Map<UnitId, PlacedFighter> survivors,
                             Set<UnitId> dead, int duels) {
    }

    private static final class Rolls implements RandomGenerator {
        private int sequence;
        private final int limit;
        private int used;

        Rolls(int sequence, int limit) {
            this.sequence = sequence;
            this.limit = limit;
        }

        @Override
        public long nextLong() {
            throw new AssertionError("Бой должен запрашивать только броски 0–4");
        }

        @Override
        public int nextInt(int bound) {
            assertEquals(5, bound);
            assertTrue(used < limit);
            used++;
            int roll = sequence % 5;
            sequence /= 5;
            return roll;
        }

        int used() {
            return used;
        }
    }
}
