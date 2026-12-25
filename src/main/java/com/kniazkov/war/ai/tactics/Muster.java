package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.TacticalRoutes.Arrival;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.combat.BattleEstimate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Подготовка штурма, когда один стек не справляется, а остальные ещё в пути. */
final class Muster {
    private static final int LIMIT = 4;
    private final Position position;
    private final Objective target;
    private final Campaign campaign;
    private final List<Column> columns = new ArrayList<>();
    private boolean direct;

    Muster(Position position, Objective target, Campaign campaign) {
        this.position = position;
        this.target = target;
        this.campaign = campaign;
    }

    void consider(Proposal attack, List<Arrival> routes) {
        direct |= attack.profitable();
        columns.add(new Column(attack.group(), attack.distance(), routes, true));
    }

    void committed(Proposal attack) {
        direct |= attack.profitable();
        columns.add(new Column(attack.group(), attack.distance(), List.of(), false));
    }

    Optional<Proposal> prepare() {
        if (columns.size() < 2 || direct) {
            return Optional.empty();
        }
        var choices = columns.stream().filter(column -> column.delay() <= LIMIT)
                .sorted(Comparator.comparingDouble(Column::priority).reversed()).limit(LIMIT).toList();
        var plans = new ArrayList<Proposal>();
        for (var first : choices) {
            for (var second : choices) {
                if (first.separate(second)) {
                    join(first, second).ifPresent(plans::add);
                    series(plans, choices, first, second);
                }
            }
        }
        return plans.stream().filter(Proposal::profitable).min(Proposal.ORDER);
    }

    private void series(List<Proposal> plans, List<Column> choices, Column first, Column second) {
        march(List.of(first, second)).ifPresent(plans::add);
        for (var third : choices) {
            if (third.separate(first) && third.separate(second)) {
                march(List.of(first, second, third)).ifPresent(plans::add);
            }
        }
    }

    private Optional<Proposal> march(List<Column> waves) {
        var dispatch = waves.stream().filter(Column::departing)
                .max(Comparator.comparingInt(Column::delay).thenComparingInt(Column::distance));
        int delay = waves.stream().mapToInt(Column::delay).max().orElseThrow();
        if (dispatch.isEmpty() || !campaign.due(target.cell(), delay)) {
            return Optional.empty();
        }
        var lead = dispatch.orElseThrow();
        var forces = waves.stream().map(Column::group).toList();
        return Optional.of(plan(lead, new Arrival(target.cell(), lead.distance()), forces, delay));
    }

    private Optional<Proposal> join(Column source, Column base) {
        var group = source.group();
        var receiver = base.group();
        if (!canJoin(source, base)) {
            return Optional.empty();
        }
        var meeting = source.routes().stream().filter(path -> path.cell().equals(receiver.origin()))
                .filter(path -> path.points() <= group.points()).findFirst();
        if (meeting.isEmpty()) {
            return Optional.empty();
        }
        var troops = new ArrayList<>(receiver.units());
        troops.addAll(group.units());
        var combined = Company.of(receiver.origin(), troops, Optional.empty());
        int delay = Math.ceilDiv(base.distance(), combined.pace());
        if (combined.profile() != receiver.profile() || !campaign.due(target.cell(), delay)) {
            return Optional.empty();
        }
        return Optional.of(plan(source, meeting.orElseThrow(), List.of(combined), delay));
    }

    private boolean canJoin(Column source, Column base) {
        var group = source.group();
        var receiver = base.group();
        if (!source.free() || !base.free() || group.origin().equals(receiver.origin())) {
            return false;
        }
        if (group.units().size() + receiver.units().size() > UnitStack.FIELD_LIMIT
                || position.troops(group.origin()).size() != group.units().size()) {
            return false;
        }
        // Вместимость уже проверена маршрутом. У получателя могут стоять и занятые воины.
        return position.view.map().hasGround(receiver.origin()) && position.troops(receiver.origin()).stream()
                .allMatch(unit -> unit.type().canJoinGarrison());
    }

    private Proposal plan(Column lead, Arrival order, List<Company> forces, int delay) {
        var waves = forces.stream().map(Company::attack).toList();
        var estimate = BattleEstimate.calculate(waves, target.defense());
        double chance = estimate.victory().doubleValue();
        double gain = chance == 0 ? 0 : target.gain(estimate, 0, waves) / (1 + delay);
        return new Proposal(lead.group(), order.cell(), gain, chance, order.points(), forces);
    }

    private record Column(Company group, int distance, List<Arrival> routes, boolean free) {
        int delay() {
            return Math.ceilDiv(Math.max(0, distance - group.points()), group.pace());
        }

        double priority() {
            return group.units().stream().mapToInt(Unit::strength).sum() / (1.0 + delay());
        }

        boolean departing() {
            return free && group.points() >= 2 && distance > group.points();
        }

        boolean separate(Column other) {
            return Collections.disjoint(group.ids(), other.group().ids());
        }
    }
}
