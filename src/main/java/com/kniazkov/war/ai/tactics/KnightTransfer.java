package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.ferry.AirSeaPass;
import com.kniazkov.war.ai.ferry.KnightJourney;
import com.kniazkov.war.ai.ferry.KnightPlans;
import com.kniazkov.war.ai.ferry.KnightSchedule;
import com.kniazkov.war.ai.ferry.KnightStep;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.rules.combat.BattleEstimate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Исполняет выгодные переброски P05/P06, повторно сверяя составы после каждой команды. */
public final class KnightTransfer {
    private final DistanceAtlas atlas;
    private final Set<KnightStep> attempted = new HashSet<>();
    private final Set<UnitId> reserved = new HashSet<>();
    private final Set<UnitId> completed = new HashSet<>();
    private Mission active;

    /**
     * Создаёт планировщик одного хода.
     * @param atlas общая география
     */
    public KnightTransfer(DistanceAtlas atlas) {
        this.atlas = atlas;
    }

    /**
     * Возвращает очередной обычный приказ, не отдавая повторно транспорт другим отрядам.
     * @param view актуальный снимок стороны
     * @param used уже принятые сухопутные задания
     * @return действие или ожидание
     */
    public Optional<Command> next(Inspection view, Set<UnitId> used) {
        reserved.clear();
        if (active == null && !hasTransport(view, used)) {
            return Optional.empty();
        }
        var position = new Position(atlas, view);
        var excluded = new HashSet<>(used);
        excluded.addAll(new Defense(position).reserve());
        excluded.addAll(completed);
        var continuing = continueMission(position, excluded);
        if (continuing.isPresent()) {
            return continuing.flatMap(this::issue);
        }
        active = null;
        return choose(position, excluded).flatMap(this::issue);
    }

    /** {@return рыцарь, носители и пассажиры, занятые активным расписанием} */
    public Set<UnitId> reserved() {
        return Set.copyOf(reserved);
    }

    private Optional<Candidate> continueMission(Position position, Set<UnitId> excluded) {
        if (active == null) {
            return Optional.empty();
        }
        var knight = position.view.ownUnit(active.knight());
        if (knight.isEmpty() || knight.orElseThrow().cell().equals(active.target())) {
            completed.add(active.knight());
            return Optional.empty();
        }
        return consider(position, active.knight(), active.target(), excluded, true);
    }

    private Optional<Command> issue(Candidate choice) {
        active = choice.mission();
        var schedule = choice.schedule();
        reserved.add(active.knight());
        reserved.addAll(schedule.carriers());
        schedule.steps().forEach(step -> reserved.addAll(step.members()));
        var next = schedule.next();
        if (next.isPresent() && !attempted.add(next.orElseThrow())) {
            completed.add(active.knight());
            active = null;
            reserved.clear();
            return Optional.empty();
        }
        return next.map(KnightStep::command);
    }

    private Optional<Candidate> choose(Position position, Set<UnitId> excluded) {
        Candidate best = null;
        for (var cell : position.view.ownStackCells()) {
            for (var knight : position.troops(cell)) {
                if (knight.type().canCarryBonuses() && !excluded.contains(knight.id())) {
                    var choice = chooseKnight(position, knight.id(), excluded);
                    if (choice.isPresent() && (best == null || choice.orElseThrow().score() > best.score())) {
                        best = choice.orElseThrow();
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private Optional<Candidate> chooseKnight(Position position, UnitId knight, Set<UnitId> excluded) {
        var unit = position.view.ownUnit(knight).orElseThrow();
        var order = unit.order();
        if (order.isPresent()) {
            return consider(position, knight, order.orElseThrow().destination(), excluded, false);
        }
        var cell = unit.cell();
        if (!unit.unit().bonuses().contains(Bonus.FLIGHT)
                && position.troops(cell).stream().noneMatch(KnightTransfer::carrier)) {
            return Optional.empty();
        }
        var targets = position.castles().stream().sorted(Comparator.comparingInt((Objective objective) ->
                distance(cell, objective.cell())).thenComparing(Objective::cell, Cell.ROW_ORDER)).limit(2).toList();
        return targets.stream().map(target -> consider(position, knight, target.cell(), excluded, false))
                .flatMap(Optional::stream).max(Comparator.comparingDouble(Candidate::score));
    }

    private Optional<Candidate> consider(Position position, UnitId knight, Cell target, Set<UnitId> excluded,
                                         boolean continuing) {
        var view = position.view;
        var owner = view.ownUnit(knight).orElseThrow();
        var from = owner.cell();
        if (from.equals(target)) {
            return Optional.empty();
        }
        var carriers = position.troops(from).stream().filter(unit -> carrier(unit) || unit.id().equals(knight))
                .filter(unit -> !excluded.contains(unit.id()))
                .filter(unit -> view.ownUnit(unit.id()).orElseThrow().order()
                        .map(order -> order.members().contains(knight)).orElse(true))
                .map(Unit::id).sorted().toList();
        var queries = carriers.stream().map(carrier -> new KnightJourney(view, knight, carrier, target, 0, excluded))
                .map(query -> new Analysis(query, AirSeaPass.INSTANCE.analyze(query))).toList();
        var order = owner.order().filter(item -> item.destination().equals(target));
        var direct = queries.stream().filter(analysis -> order.isEmpty()
                || order.orElseThrow().members().contains(analysis.query().carrier()))
                .map(Analysis::plans).map(KnightPlans::direct).flatMap(Optional::stream)
                .min(Comparator.comparingInt(KnightSchedule::arrivalRound).thenComparing(plan -> !plan.attackReady()));
        boolean ordered = order.isPresent();
        return queries.stream().map(analysis -> candidate(position, analysis, direct, continuing, ordered))
                .flatMap(Optional::stream).max(Comparator.comparingDouble(Candidate::score));
    }

    private Optional<Candidate> candidate(Position position, Analysis analysis, Optional<KnightSchedule> direct,
                                          boolean continuing, boolean ordered) {
        var query = analysis.query();
        var chosen = analysis.plans().best();
        if (chosen.isEmpty() || !continuing && !improved(direct, chosen.orElseThrow(), ordered)) {
            return Optional.empty();
        }
        var plan = chosen.orElseThrow();
        double gain = benefit(position, query.target(), plan);
        return gain > 0 ? Optional.of(new Candidate(new Mission(query.knight(), query.target()), plan,
                gain / (1 + plan.arrivalRound()))) : Optional.empty();
    }

    private static boolean improved(Optional<KnightSchedule> baseline, KnightSchedule schedule, boolean ordered) {
        return (ordered || schedule.carriers().size() > 1) && baseline.map(direct ->
                schedule.arrivalRound() < direct.arrivalRound() || schedule.arrivalRound() == direct.arrivalRound()
                        && schedule.attackReady() && !direct.attackReady()).orElse(true);
    }

    private static double benefit(Position position, Cell goal, KnightSchedule schedule) {
        var target = position.target(goal);
        if (target == null) {
            return 1;
        }
        var last = schedule.steps().getLast();
        var units = last.members().stream().sorted().map(id -> position.view.ownUnit(id).orElseThrow().unit()).toList();
        var force = Company.of(last.from(), units, Optional.empty());
        var waves = List.of(force.attack());
        return target.gain(BattleEstimate.calculate(waves, target.defense()), 0, waves);
    }

    private static boolean hasTransport(Inspection view, Set<UnitId> used) {
        var units = view.ownStackCells().stream().flatMap(cell -> view.ownStack(cell).orElseThrow().units().stream())
                .filter(unit -> !used.contains(unit.id())).toList();
        long transports = units.stream().filter(KnightTransfer::carrier).limit(2).count();
        return transports == 2 || transports == 1
                && units.stream().anyMatch(unit -> unit.bonuses().contains(Bonus.FLIGHT));
    }

    private static boolean carrier(Unit unit) {
        return unit.type().canFly() || !unit.type().canJoinGarrison();
    }

    private static int distance(Cell a, Cell b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y()));
    }

    private record Analysis(KnightJourney query, KnightPlans plans) {
    }

    private record Mission(UnitId knight, Cell target) {
    }

    private record Candidate(Mission mission, KnightSchedule schedule, double score) {
    }
}
