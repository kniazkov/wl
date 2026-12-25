package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Сравнивает заказы одного замка по сроку обороны, пути к цели и сохранённой подготовке. */
final class Reinforcements {
    private static final int MARCH = 10;
    static final int RESERVE = 6;
    private final Position position;
    private final OwnCastleView town;
    private final List<Unit> guards;
    private final List<Threat> attacks = new ArrayList<>();
    private final boolean port;

    Reinforcements(Position position, OwnCastleView town, Threats threats, boolean port) {
        this.position = position;
        this.town = town;
        this.port = port;
        guards = position.troops(town.castle());
        var side = position.view.observer();
        var current = new Garrison(side, guards, Optional.empty());
        for (var strike : AttackWindow.possible(side, threats.at(town.castle()))) {
            if (strike.releases() > 0) {
                double risk = strike.risk(town, current, town.fortification());
                if (risk > 0) {
                    attacks.add(new Threat(strike, risk));
                }
            }
        }
    }

    List<Recruit> options() {
        var result = new ArrayList<Recruit>();
        if (guards.size() < UnitStack.CASTLE_LIMIT) {
            for (var type : town.products()) {
                if (type.canJoinGarrison()) {
                    propose(type).ifPresent(result::add);
                }
            }
        }
        return result;
    }

    private Optional<Recruit> propose(UnitType type) {
        var order = town.order().filter(active -> active.type() == type).orElseGet(() -> new ProductionOrder(type));
        var training = Training.of(order, Treasury.bonuses(guards));
        double invested = investment(order);
        var aid = defend(training, invested);
        if (aid.isPresent()) {
            return aid;
        }
        return march(training, invested);
    }

    private static double investment(ProductionOrder order) {
        return (double) order.type().strength() * order.spentRounds()
                / (order.spentRounds() + order.remainingRounds());
    }

    private Optional<Recruit> defend(Training training, double invested) {
        if (attacks.isEmpty() || training.first() > 2) {
            return Optional.empty();
        }
        var force = new Garrison(position.view.observer(), guards, Optional.of(training));
        int count = 0;
        double saved = 0;
        for (var threat : attacks) {
            var attack = threat.attack();
            if (attack.releases() >= training.first()) {
                double gain = threat.risk() - attack.risk(town, force, town.fortification());
                if (gain > saved) {
                    saved = gain;
                    count = Math.min(UnitStack.CASTLE_LIMIT - guards.size(), training.count(attack.releases()));
                }
            }
        }
        double loss = town.order().map(Reinforcements::investment).orElse(0.0) - invested;
        if (saved <= loss) {
            return Optional.empty();
        }
        return Optional.of(new Recruit(town.castle(), town.castle(), training, count, saved, invested));
    }

    private Optional<Recruit> march(Training training, double invested) {
        var type = training.type();
        var home = town.castle();
        if (enough(training)) {
            return Optional.empty();
        }
        var profile = MovementProfile.of(UnitCatalog.V1, type);
        var route = position.routes.firstCastle(home, position.view.observer(), profile, type.movement(), MARCH);
        if (route.isPresent()) {
            var path = route.orElseThrow();
            int turns = Math.ceilDiv(path.points(), type.movement());
            if (turns <= 2 || type.strength() >= RESERVE || onlySource()) {
                return Optional.of(reserve(training, path.cell(), turns, invested));
            }
        }
        if (port && !type.canFly() && guards.size() < UnitStack.FIELD_LIMIT) {
            return Optional.of(reserve(training, home, 1, invested));
        }
        return Optional.empty();
    }

    private boolean enough(Training training) {
        return guards.size() >= UnitStack.FIELD_LIMIT && training.type().strength() < RESERVE
                && training.spent() == 0;
    }

    private boolean onlySource() {
        return position.view.ownCastleCells().size() == 1
                && town.products().stream().noneMatch(type -> type.canJoinGarrison() && type.strength() >= RESERVE);
    }

    private Recruit reserve(Training training, Cell target, int turns, double invested) {
        int delay = training.first() + turns - 1;
        // Половина оценки приходится на силу в составе армии, половина на своевременный выход к цели.
        double value = training.type().strength() * (1 + Math.pow(0.5, delay / 3.0)) / 2;
        return new Recruit(town.castle(), target, training, 1, 0, value + invested);
    }

    private record Threat(AttackWindow attack, double risk) {
    }
}
