package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.distance.TacticalRoutes.Arrival;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Сравнивает доступные действия сухопутных и летающих отрядов по сведениям одного наблюдателя. */
public final class Tactics implements Pass<Inspection, Optional<Tactics.Action>> {
    private final DistanceAtlas atlas;
    private final Set<UnitId> used;
    private final Campaign campaign;

    /**
     * Готовит независимый расчёт для одной позиции.
     * @param atlas общая география партии
     * @param used уже получившие приказ в этом ходу
     */
    public Tactics(DistanceAtlas atlas, Set<UnitId> used) {
        this(atlas, used, Campaign.EMPTY);
    }

    /**
     * Использует уже собранную P01 позицию, не повторяя осмотр.
     * @param atlas география партии
     * @param used уже занятые воины
     * @param graph неизменяемый граф текущей стороны
     */
    public Tactics(DistanceAtlas atlas, Set<UnitId> used, PositionGraph graph) {
        this(atlas, used, Campaign.of(graph));
    }

    private Tactics(DistanceAtlas atlas, Set<UnitId> used, Campaign campaign) {
        this.atlas = atlas;
        this.used = Set.copyOf(used);
        this.campaign = campaign;
    }

    @Override
    public Optional<Action> analyze(Inspection view) {
        var position = new Position(atlas, view, campaign);
        var defense = new Defense(position);
        var companies = new Companies(position, used, defense);
        var choices = new Options(position, defense, reserved(view));
        for (var group : companies.available()) {
            choices.offer(group);
        }
        choices.committed(companies);
        return choices.best().or(() -> cancel(view));
    }

    /**
     * Проверяет бой или обследование после подхода. В штурме участвуют только доступные волны.
     * @param view обновлённая позиция
     * @param entry ожидающий подтверждения приказ
     * @return подтверждение или отмена
     */
    public Action confirm(Inspection view, OrderView entry) {
        var order = entry.order();
        var target = order.destination();
        var position = new Position(atlas, view, campaign);
        var objective = Breakthrough.reassess(position, campaign, target);
        var defense = new Defense(position);
        var companies = new Companies(position, used, defense);
        var lead = Company.of(entry.origin(), companies.assigned(entry), Optional.of(order));
        if (!companies.canDepart(lead) || !new FinalRoutes(position).ready(lead, target)) {
            return cancel(entry);
        }
        boolean proceed = objective != null ? profitable(position, defense, objective, lead, companies)
                : new Visits(position, defense, Set.of()).consider(lead, new Arrival(target, 2))
                        .filter(Proposal::profitable).isPresent();
        if (proceed) {
            return new Action(FieldCommand.Go.INSTANCE, order.members(), Optional.of(target));
        }
        return cancel(entry);
    }

    private boolean profitable(Position position, Defense defense, Objective target, Company lead, Companies groups) {
        var assault = new Assault(target, defense, Set.of());
        if (assault.consider(lead, 2).profitable()) {
            return true;
        }
        for (var group : groups.available()) {
            var routes = position.routes.find(group.origin(), position.view.observer(), group.profile(),
                    group.units().size(), group.points(), false);
            routes.stream().filter(route -> route.cell().equals(target.cell()))
                    .forEach(route -> assault.consider(group, route.points()));
        }
        return assault.series(Optional.of(lead)).filter(Proposal::profitable).isPresent();
    }

    private Set<Cell> reserved(Inspection view) {
        var targets = new HashSet<Cell>();
        for (var entry : view.ownOrders()) {
            if (!Collections.disjoint(used, entry.order().members())) {
                targets.add(entry.order().destination());
            }
        }
        return Set.copyOf(targets);
    }

    static Action action(Position position, Proposal proposal) {
        var group = proposal.group();
        var target = proposal.target();
        var destination = Optional.of(target).filter(cell -> position.target(cell) != null
                || position.town(cell) == null && position.view.map().objectAt(cell).isPresent()
                || position.view.bag(cell) == BagInspectionView.HIDDEN
                && group.units().stream().anyMatch(unit -> unit.type().canCarryBonuses()));
        return new Action(group.command(target), group.ids(), destination);
    }

    private Optional<Action> cancel(Inspection view) {
        return view.ownOrders().stream().filter(entry -> Collections.disjoint(entry.order().members(), used))
                .findFirst().map(this::cancel);
    }

    private Action cancel(OrderView entry) {
        var ids = entry.order().members();
        return new Action(new CancelOrder(ids), ids, Optional.empty());
    }

    /**
     * Одно действие выбранного плана.
     * @param command приказ, который пройдёт обычную проверку ядра
     * @param members бойцы, занятые приказом и подготовкой удара
     * @param destination цель боя или посещения для проверки остатка хода
     */
    public record Action(Command command, Set<UnitId> members, Optional<Cell> destination) {
        /** Фиксирует состав до отправки приказа. */
        public Action {
            members = Set.copyOf(members);
        }
    }

    private final class Options {
        private final Position position;
        private final Defense defense;
        private final Set<Cell> reserved;
        private final Visits visits;
        private final Breakthrough siege;
        private final Map<Cell, Assault> assaults = new LinkedHashMap<>();
        private final Map<Cell, Muster> musters = new LinkedHashMap<>();
        private final List<Proposal> plans = new ArrayList<>();
        private final List<Proposal> meetings = new ArrayList<>();

        Options(Position position, Defense defense, Set<Cell> reserved) {
            this.position = position;
            this.defense = defense;
            this.reserved = reserved;
            visits = new Visits(position, defense, reserved);
            siege = new Breakthrough(position, campaign, defense, reserved);
        }

        void offer(Company group) {
            var routes = new Passages(position, defense, reserved).offer(group, plans);
            siege.consider(group, routes);
            for (var route : routes) {
                var cell = route.cell();
                var target = position.target(cell);
                if (target == null) {
                    friendly(group, route);
                } else if (position.view.map().hasGround(cell)) {
                    var attack = assaults.computeIfAbsent(cell, key -> new Assault(target, defense, reserved));
                    var plan = attack.consider(group, route.points());
                    plans.add(plan);
                    if (campaign.active(cell)) {
                        musters.computeIfAbsent(cell, key -> new Muster(position, target, campaign))
                                .consider(plan, routes);
                    }
                }
            }
        }

        void committed(Companies companies) {
            if (musters.isEmpty()) {
                return;
            }
            for (var entry : position.view.ownOrders()) {
                var cell = entry.order().destination();
                if (musters.containsKey(cell) && !Collections.disjoint(used, entry.order().members())) {
                    var march = Company.of(entry.origin(), companies.assigned(entry), Optional.of(entry.order()));
                    if (companies.canDepart(march)) {
                        var routes = position.routes.find(entry.origin(), position.view.observer(), march.profile(),
                                march.units().size(), march.points(), true);
                        var probe = new Assault(position.target(cell), defense, Set.of());
                        routes.stream().filter(route -> route.cell().equals(cell)).findFirst()
                                .map(route -> probe.consider(march, route.points()))
                                .ifPresent(musters.get(cell)::committed);
                    }
                }
            }
        }

        private void friendly(Company group, Arrival route) {
            var cell = route.cell();
            visits.consider(group, route).ifPresent(plans::add);
            var town = position.town(cell);
            if (town != null) {
                double gain = defense.reinforcement(group, town);
                plans.add(new Proposal(group, cell, gain, 1, route.points()));
                return;
            }
            if (position.town(group.origin()) == null && position.view.map().hasGround(cell)
                    && position.troops(group.origin()).size() == group.units().size()
                    && position.troops(cell).size() >= group.units().size()
                    && position.troops(cell).stream().allMatch(unit -> unit.type().canJoinGarrison())) {
                meetings.add(new Proposal(group, cell, 1, 1, route.points()));
            }
        }

        private Optional<Action> fortify() {
            if (campaign.round() == 0) {
                return Optional.empty();
            }
            return new Fortifications(position, campaign).next(plans);
        }

        Optional<Action> best() {
            for (var entry : assaults.entrySet()) {
                var series = entry.getValue().series(Optional.empty()).filter(Proposal::profitable);
                if (series.isPresent()) {
                    plans.add(series.orElseThrow());
                } else if (musters.containsKey(entry.getKey())) {
                    musters.get(entry.getKey()).prepare().ifPresent(plans::add);
                }
            }
            var normal = new Fronts(position, defense).choose(plans);
            return normal.or(this::fortify).or(siege::next)
                    .or(() -> meetings.stream().sorted(Proposal.ORDER).map(new FinalRoutes(position)::refine)
                            .flatMap(Optional::stream).findFirst().map(proposal -> action(position, proposal)));
        }
    }
}
