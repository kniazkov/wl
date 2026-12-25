package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.view.MarchStage;
import com.kniazkov.war.engine.movement.Board;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.TravelTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Переходы к объектам. Номер приказа уникален только в пределах одной стороны.
 * @param bySide начатые этапы по стороне и действующему приказу
 */
public record MarchHistory(Map<Side, Map<Long, MarchStage>> bySide) {
    /** Нет незаконченных переходов. */
    public static final MarchHistory EMPTY = new MarchHistory(Map.of());

    /**
     * Копирует записи сторон.
     * @throws IllegalArgumentException при пустой группе или недопустимом номере
     */
    public MarchHistory {
        var copy = new EnumMap<Side, Map<Long, MarchStage>>(Side.class);
        bySide.forEach((side, entries) -> {
            if (entries.isEmpty() || entries.keySet().stream().anyMatch(number -> number <= 0)) {
                throw new IllegalArgumentException("Недопустимый набор походов");
            }
            copy.put(side, Map.copyOf(entries));
        });
        bySide = Map.copyOf(copy);
    }

    /**
     * Выбирает только собственные приказы наблюдателя.
     * @param side наблюдатель
     * @return его незаконченные переходы
     */
    public Map<Long, MarchStage> of(Side side) {
        return bySide.getOrDefault(side, Map.of());
    }

    MarchHistory next(GameSnapshot before, WorldState updated, TurnState next) {
        if (next.phase().terminal()) {
            return EMPTY;
        }
        var after = updated.snapshot();
        if (after.orders() == before.world().orders() && after.deployment() == before.world().deployment()) {
            return this;
        }
        var result = new EnumMap<Side, Map<Long, MarchStage>>(Side.class);
        for (var order : after.orders().queue()) {
            if (ordinary(order) && updated.map().objectById(order.destination()).isPresent()) {
                advance(before, updated, order).ifPresent(stage -> result
                        .computeIfAbsent(order.issuer(), side -> new HashMap<>()).put(order.sequence(), stage));
            }
        }
        return result.equals(bySide) ? this : new MarchHistory(result);
    }

    private static boolean ordinary(MoveOrder order) {
        return order.goal().kind() == OrderGoal.Kind.TRAVEL && order.goal().pursued().isEmpty();
    }

    private Optional<MarchStage> advance(GameSnapshot before, WorldState updated, MoveOrder order) {
        var member = order.members().iterator().next();
        var prior = before.world().orders().orderOf(member).filter(old -> old.members().equals(order.members()));
        if (prior.isEmpty()) {
            return Optional.empty();
        }
        var previous = prior.orElseThrow();
        var active = Optional.ofNullable(of(order.issuer()).get(previous.sequence()))
                .filter(stage -> unchanged(before.world(), updated, stage));
        // Назначение приказа само по себе ещё не означает, что отряд куда-то пошёл.
        if (previous.sequence() != order.sequence() || before.turn().phase() != TurnPhase.ORDERS
                || before.turn().side().filter(order.issuer()::equals).isEmpty()) {
            return active;
        }
        var origin = before.world().deployment().location(member).orElseThrow();
        if (updated.snapshot().deployment().location(member).orElseThrow().equals(origin)
                || active.filter(stage -> stage.target().equals(order.destination())).isPresent()) {
            return active;
        }
        var leg = new MarchStage.Leg(origin, order.destination());
        return begin(updated, order, before.turn().round(), leg, active);
    }

    private boolean unchanged(WorldSnapshot before, WorldState updated, MarchStage stage) {
        var goal = stage.target();
        return switch (updated.map().objectById(goal).orElseThrow().type()) {
            case CASTLE -> before.deployment().castle(goal).owner()
                    == updated.snapshot().deployment().castle(goal).owner();
            case RUINS -> !updated.ruinsTaken(goal);
            case TEMPLE, LIBRARY -> true;
        };
    }

    private Optional<MarchStage> begin(WorldState updated, MoveOrder order, int round,
                                        MarchStage.Leg leg, Optional<MarchStage> active) {
        var units = order.members().stream().map(id -> updated.unit(id).orElseThrow()).toList();
        var board = new Board(updated);
        boolean encounter = board.hostile(leg.target(), order.issuer()) || board.guarded(leg.target());
        var delay = TravelTime.delay(updated.map(), updated.rules().units(), units, order, encounter);
        if (delay.isEmpty()) {
            return Optional.empty();
        }
        int deadline = (int) Math.min(Integer.MAX_VALUE, (long) round + delay.orElseThrow());
        var legs = new ArrayList<MarchStage.Leg>();
        active.ifPresent(stage -> legs.addAll(stage.legs()));
        if (legs.size() == MarchStage.LIMIT) {
            legs.removeFirst();
        }
        legs.add(leg);
        return Optional.of(new MarchStage(round, deadline, legs));
    }

    void validate(WorldSnapshot world, TurnState turn) {
        if (!world.deployment().castleOwners().containsAll(bySide.keySet())
                || turn.phase().terminal() && !bySide.isEmpty()) {
            throw new IllegalArgumentException("Поход выбывшей стороны или после окончания партии");
        }
        bySide.forEach((side, entries) -> entries.forEach((number, stage) -> {
            var order = world.orders().number(side, number)
                    .orElseThrow(() -> new IllegalArgumentException("Поход без приказа"));
            if (!ordinary(order) || stage.began() > turn.round()
                    || order.cursor() > 0 && !order.destination().equals(stage.target())) {
                throw new IllegalArgumentException("Этап не соответствует приказу или раунду");
            }
        }));
    }

    void validateMap(WorldState world) {
        WorldMap map = world.map();
        bySide.forEach((side, entries) -> entries.forEach((number, stage) -> {
            var order = world.snapshot().orders().number(side, number).orElseThrow();
            if (map.objectById(order.destination()).isEmpty()) {
                throw new IllegalArgumentException("Для похода нужен приказ к объекту");
            }
            if (stage.deadline() - stage.began() > map.size() * map.size()) {
                throw new IllegalArgumentException("Недопустимый срок похода");
            }
            for (var leg : stage.legs()) {
                if (!map.contains(leg.origin()) || !map.contains(leg.target())
                        || map.objectAt(leg.origin()).filter(site -> !site.origin().equals(leg.origin())).isPresent()
                        || map.objectById(leg.target()).isEmpty()) {
                    throw new IllegalArgumentException("Переход за пределами карты или к отсутствующему объекту");
                }
            }
        }));
    }
}
