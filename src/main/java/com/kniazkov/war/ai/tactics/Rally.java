package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.combat.BattleEstimate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Подбор части свободного отряда для усиления передовой группы к следующему штурму. */
final class Rally {
    private final Position position;
    private final Objective target;
    private final List<Company> sources;
    private final List<Transfer> plans = new ArrayList<>();
    private final List<Company> castles = new ArrayList<>();

    Rally(Position position, Objective target, List<Company> sources) {
        this.position = position;
        this.target = target;
        this.sources = sources;
    }

    void reinforce(Company base, double chance) {
        var site = base.origin();
        var garrison = position.town(site) != null;
        int room = (garrison ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT) - position.troops(site).size();
        if (!receives(base, room)) {
            return;
        }
        if (garrison && canAssemble()) {
            castles.add(base);
        }
        for (var source : sources) {
            if (!available(source, site)) {
                continue;
            }
            var reinforcements = select(source, base, room);
            if (!reinforcements.isEmpty()) {
                var support = Company.of(source.origin(), reinforcements, Optional.empty());
                if (close(support, site)) {
                    consider(base, chance, support);
                }
            }
        }
    }

    private boolean canAssemble() {
        // Ближайшая крепость может быть за пределами восьми клеток контакта с последним замком.
        return position.mobilizing || target.victory() > 0 && position.view.ownCastleCells().size() > 1;
    }

    private boolean receives(Company base, int room) {
        return room > 0 && base.order().isEmpty() && position.view.map().hasGround(base.origin());
    }

    private boolean available(Company source, Cell site) {
        return !source.origin().equals(site) && source.order().isEmpty()
                && position.view.map().hasGround(source.origin());
    }

    private List<Unit> select(Company source, Company base, int room) {
        var pool = new ArrayList<>(base.units());
        pool.addAll(source.units().stream().sorted(Comparator.comparingInt(Unit::strength).reversed())
                .limit(room).toList());
        pool.sort(Comparator.comparingInt(Unit::strength).reversed());
        return pool.stream().limit(UnitStack.FIELD_LIMIT).filter(unit -> source.ids().contains(unit.id()))
                .limit(UnitStack.FIELD_LIMIT - 1).toList();
    }

    private boolean close(Company support, Cell site) {
        int dx = Math.abs(site.x() - support.origin().x());
        int dy = Math.abs(site.y() - support.origin().y());
        return Math.max(dx, dy) <= support.points() + 1;
    }

    private void consider(Company base, double chance, Company support) {
        var joined = new ArrayList<>(base.units());
        joined.addAll(support.units());
        joined.sort(Comparator.comparingInt(Unit::strength).reversed());
        var combined = Company.of(base.origin(), joined.stream().limit(UnitStack.FIELD_LIMIT).toList(),
                Optional.empty());
        if (reaches(support, base.origin(), support.points())) {
            consider(new Assembly.Plan(combined, support, 1), chance);
        }
    }

    private void consider(Assembly.Plan plan, double chance) {
        var combined = plan.force();
        var waves = List.of(combined.attack());
        var battle = BattleEstimate.calculate(waves, target.defense());
        if (battle.victory().doubleValue() <= chance) {
            return;
        }
        double gain = target.gain(battle, 0, waves) / plan.turns();
        if (gain > 0 && strikes(combined)) {
            plans.add(new Transfer(plan.first(), combined, gain));
        }
    }

    private boolean strikes(Company force) {
        var paths = position.routes.within(force.origin(), position.view.observer(), force.profile(),
                force.units().size(), force.pace(), 3);
        return paths.stream().anyMatch(path -> path.cell().equals(target.cell()));
    }

    private boolean reaches(Company force, Cell goal, int points) {
        var paths = position.routes.find(force.origin(), position.view.observer(), force.profile(),
                force.units().size(), points, false);
        return paths.stream().anyMatch(path -> path.cell().equals(goal));
    }

    void offer(Fronts fronts, double immediate) {
        if (plans.isEmpty() && immediate == 0) {
            for (var base : castles) {
                new Assembly(position, base, sources).plan().ifPresent(plan -> consider(plan, 0));
            }
        }
        plans.stream().filter(plan -> plan.gain() > immediate).max(Comparator.comparingDouble(Transfer::gain))
                .ifPresent(transfer -> fronts.gather(target, transfer.force(), transfer.gain(), transfer.order()));
    }

    private record Transfer(Company support, Company force, double gain) {
        Tactics.Action order() {
            return new Tactics.Action(support.command(force.origin()), force.ids(), Optional.empty());
        }
    }
}
