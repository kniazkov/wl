package com.kniazkov.war.ai.approach;

import com.kniazkov.war.ai.ferry.AssaultStep;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Общая точная проверка обычных приказов в течение одного условного хода. */
public final class RouteReplay {
    private PresumedPosition position;
    private final Set<UnitId> excluded;
    private final Set<UnitId> carriers = new HashSet<>();
    private final Set<UnitId> moved = new HashSet<>();
    private final List<ApproachStep> steps = new ArrayList<>();

    /**
     * Начинает воспроизведение из полной модели, но без изменения живой партии.
     * @param position условная исходная позиция
     * @param excluded уже зарезервированные локальные номера
     */
    public RouteReplay(PresumedPosition position, Set<UnitId> excluded) {
        this.position = position;
        this.excluded = Set.copyOf(excluded);
    }

    /** {@return текущая проверенная расстановка} */
    public PresumedPosition position() {
        return position;
    }

    /** {@return обычные проверенные приказы с точными остатками} */
    public List<ApproachStep> steps() {
        return List.copyOf(steps);
    }

    /** {@return задействованные носители, включая те, которые не двигались} */
    public Set<FighterRef> carriers() {
        return references(carriers);
    }

    /** {@return все реально использованные ресурсы, в том числе сопровождающие войска} */
    public Set<FighterRef> resources() {
        var result = new HashSet<>(moved);
        result.addAll(carriers);
        return references(result);
    }

    /**
     * Проверяет доступность носителей из расписания P07.
     * @param planned заявленные носители (включая самостоятельного рыцаря)
     * @return доступны ли все в этой ветви
     */
    public boolean reserve(Set<UnitId> planned) {
        if (!Collections.disjoint(planned, excluded) || planned.stream().anyMatch(id ->
                position.roster().fighter(id)
                        .filter(fighter -> fighter.model().owner() == position.actor()).isEmpty())) {
            return false;
        }
        carriers.addAll(planned);
        return true;
    }

    /**
     * Воспроизводит небоевой приказ, проверяя каждую клетку и итоговые остатки.
     * @param step назначенный приказ P07
     * @return подтверждено ли перемещение целиком
     */
    public boolean move(AssaultStep step) {
        if (!peaceful(step.action())) {
            return false;
        }
        var forecast = route(step);
        if (forecast.isEmpty()) {
            return false;
        }
        var path = forecast.orElseThrow().path();
        var from = step.from();
        for (int i = 0; i < path.size(); i++) {
            var to = position.site(path.get(i));
            var action = i == path.size() - 1 ? step.action() : Action.ENTER;
            if (!advance(from, to, step.members(), action)) {
                return false;
            }
            from = to;
        }
        if (!from.equals(position.site(step.to())) || !balancesMatch(step)) {
            return false;
        }
        moved.addAll(step.members());
        record(step, forecast.orElseThrow());
        return true;
    }

    /**
     * Воспроизводит один обычный шаг прямого пути P03 без посадки или высадки.
     * @param from исходная клетка
     * @param to соседняя цель
     * @param participants выбранные локальные номера
     * @return подтверждён ли вход
     */
    public boolean enter(Cell from, Cell to, Set<UnitId> participants) {
        if (!position.board().adjacent(from, to)) {
            return false;
        }
        return forecast(from, to, participants, Action.ENTER).filter(route -> move(new AssaultStep(
                0, from, to, participants, Action.ENTER, route.lastStep().orElseThrow().after()))).isPresent();
    }

    /**
     * Подтверждает конечную команду штурма без оплаты и без исполнения.
     * @param step последний приказ
     * @return путь, если действие непосредственно доступно
     */
    public Optional<RouteForecast> attack(AssaultStep step) {
        if (step.action() != Action.ATTACK) {
            return Optional.empty();
        }
        var forecast = route(step).filter(value -> value.arrival().orElseThrow().cell().equals(step.from()));
        forecast.ifPresent(value -> record(step, value));
        return forecast;
    }

    private Optional<RouteForecast> route(AssaultStep step) {
        if (step.round() != 0 || !position.map().contains(step.from()) || !position.map().contains(step.to())
                || !step.after().keySet().equals(step.members())) {
            return Optional.empty();
        }
        return forecast(step.from(), step.to(), step.members(), step.action()).filter(route ->
                route.lastStep().orElseThrow().after().equals(step.after()));
    }

    private Optional<RouteForecast> forecast(Cell from, Cell to, Set<UnitId> participants, Action expected) {
        var group = group(from, participants);
        if (group.isEmpty() || !support(group.orElseThrow(), to, expected)) {
            return Optional.empty();
        }
        var route = new RouteSchedule(group.orElseThrow()).forecast(to, List.of());
        return ready(route) && route.lastStep().orElseThrow().action() == expected ? Optional.of(route)
                : Optional.empty();
    }

    private Optional<RouteGroup> group(Cell from, Set<UnitId> participants) {
        var board = position.board();
        var units = board.units(from).stream().filter(unit -> participants.contains(unit.id())).toList();
        if (participants.isEmpty() || participants.size() > UnitStack.FIELD_LIMIT || units.size() != participants.size()
                || !Collections.disjoint(participants, excluded)
                || units.stream().anyMatch(unit -> unit.owner() != position.actor())) {
            return Optional.empty();
        }
        return Optional.of(new RouteGroup(board, position.actor(), from, units));
    }

    private boolean support(RouteGroup group, Cell to, Action action) {
        var cell = action == Action.BOARD ? Optional.of(to)
                : action == Action.LAND || action == Action.ATTACK && !group.mobile()
                ? Optional.of(group.origin()) : Optional.<Cell>empty();
        if (cell.isEmpty()) {
            return true;
        }
        // Даже неподвижный корабль обязан быть доступен. Выбор среди нескольких
        // эквивалентных кораблей устойчив и не использует их скрытую историю.
        var carrier = group.board().units(cell.orElseThrow()).stream()
                .filter(unit -> unit.owner() == position.actor() && !unit.type().canJoinGarrison())
                .map(Unit::id).filter(id -> !excluded.contains(id)).min(UnitId::compareTo);
        carrier.ifPresent(carriers::add);
        return carrier.isPresent();
    }

    private boolean advance(Cell from, Cell to, Set<UnitId> members, Action expected) {
        if (!position.board().adjacent(from, to)) {
            return false;
        }
        var points = expected == Action.ENTER
                ? group(from, members).flatMap(value -> OrdinaryReplay.points(value, to))
                : forecast(from, to, members, expected).map(route -> route.lastStep().orElseThrow().after());
        if (points.isEmpty()) {
            return false;
        }
        var balances = points.orElseThrow();
        var placements = position.board().units(from).stream().filter(unit -> members.contains(unit.id()))
                .map(unit -> new PlacedFighter(unit.withRemainingMovement(balances.get(unit.id())), to)).toList();
        position = position.arrive(placements, List.of(to));
        return true;
    }

    private boolean balancesMatch(AssaultStep step) {
        return step.members().stream().allMatch(id -> position.roster().fighter(id)
                .filter(fighter -> fighter.model().remainingMovement() == step.after().get(id)).isPresent());
    }

    private static boolean ready(RouteForecast route) {
        return route.status() == RouteForecast.Status.REACHED && route.pauses().isEmpty()
                && route.arrival().orElseThrow().round() == 0;
    }

    private static boolean peaceful(Action action) {
        return action == Action.ENTER || action == Action.BOARD || action == Action.LAND;
    }

    private void record(AssaultStep step, RouteForecast route) {
        var remaining = step.after().entrySet().stream().collect(Collectors.toUnmodifiableMap(
                item -> position.roster().reference(item.getKey()).orElseThrow(), java.util.Map.Entry::getValue));
        steps.add(new ApproachStep(step.from(), step.to(), step.action(), route.path(), remaining));
    }

    private Set<FighterRef> references(Set<UnitId> ids) {
        return ids.stream().map(id -> position.roster().reference(id).orElseThrow())
                .collect(Collectors.toUnmodifiableSet());
    }
}
