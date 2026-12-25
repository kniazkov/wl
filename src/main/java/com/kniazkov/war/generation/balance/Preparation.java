package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.balance.BalanceResult.Siege;
import com.kniazkov.war.generation.content.ContentResult.Castle;
import com.kniazkov.war.rules.combat.AssaultOdds;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** Достаточное свидетельство захвата нейтрального источника транспорта без случайных находок. */
final class Preparation {
    private static final int WAVE = 8;
    private final Board board;
    private final Cell origin;
    private final UnitType type;
    private final int income;

    Preparation(Board board, Cell origin, Castle home) {
        this.board = board;
        this.origin = origin;
        type = home.spec().startingCompanion();
        income = home.spec().tax() - home.garrison().stream().mapToInt(UnitType::salary).sum();
    }

    Optional<Siege> prove(Cell target, Castle town) {
        var powers = town.garrison().stream().map(UnitType::strength).toList();
        var odds = new AssaultOdds(powers, town.fortification());
        var direct = prepare(target, odds, false);
        return direct.isPresent() || board.levels == 1 ? direct : prepare(target, odds, true);
    }

    private Optional<Siege> prepare(Cell target, AssaultOdds odds, boolean temples) {
        var staging = new Deployment(board, origin);
        var waves = new ArrayList<List<Integer>>();
        var routes = new ArrayList<List<Cell>>();
        for (int i = 0; i < board.walls.get(target).length; i++) {
            var route = staging.stage(target, temples);
            if (route.isEmpty()) {
                break;
            }
            routes.add(route);
            int strength = type.strength() + (int) route.stream().distinct()
                    .filter(cell -> board.temples[board.index(cell)] != 0).count();
            waves.add(Collections.nCopies(WAVE, Math.min(9, strength)));
            var chance = odds.capture(waves);
            if (chance.compareTo(Assaults.HALF) >= 0) {
                return budget(target, routes, chance);
            }
            if (chance.signum() == 0) {
                break;
            }
        }
        return Optional.empty();
    }

    // По одной волне за раз. Пока она в пути, очередь свободна. Перед штурмом даём всем полный раунд.
    private Optional<Siege> budget(Cell target, List<List<Cell>> routes, BigDecimal chance) {
        long rounds = 1;
        long balance = SideEconomy.INITIAL.gold();
        long minimum = balance;
        int salary = 0;
        for (var route : routes) {
            for (int i = 0; i < WAVE; i++) {
                int duration = type.productionTime().orElseThrow();
                rounds += duration;
                balance += (long) (income - salary) * duration - type.salary();
                salary += type.salary();
            }
            int travel = travel(route);
            rounds += travel;
            balance += (long) (income - salary) * travel;
            minimum = Math.min(minimum, balance);
        }
        minimum = Math.min(minimum, balance + income - salary);
        if (minimum < 0 && income <= 0) {
            return Optional.empty();
        }
        long wait = minimum < 0 ? Math.ceilDiv(-minimum, income) : 0;
        return Optional.of(new Siege(target, type, routes, wait, wait + rounds, chance));
    }

    private int travel(List<Cell> route) {
        int[] costs = board.costs(MovementProfile.of(UnitCatalog.V1, type));
        int points = type.movement();
        int rounds = 1;
        for (Cell cell : route) {
            int cost = board.castle[board.index(cell)] ? 2 : costs[board.index(cell)];
            if (cost > points) {
                points = type.movement();
                rounds++;
            }
            points -= cost;
        }
        return rounds;
    }
}
