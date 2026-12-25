package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.core.command.CastleCommand.Production;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Распределение ближайших выпусков между замками одной стороны с общей казной. */
public final class Mobilization {
    private static final int HORIZON = 10;
    private final Position position;

    /**
     * Готовит оценку на момент выбора производства.
     * @param atlas география партии
     * @param view доступные владельцу сведения
     */
    public Mobilization(DistanceAtlas atlas, Inspection view) {
        position = new Position(atlas, view);
    }

    /**
     * Выбирает изменения действующих заказов. У каждого замка не больше одной команды.
     * @param managed уже проверенные замки в этом ходу
     * @param ships верфи со строительством судна
     * @param ports замки на берегах, с которых можно отправить десант
     * @return смена, запуск или остановка заказов
     */
    public List<Production> plan(Set<Cell> managed, Set<Cell> ships, Set<Cell> ports) {
        var payroll = new Payroll(position.view, HORIZON);
        var threats = new Threats(position, true);
        var chosen = new LinkedHashMap<Cell, UnitType>();
        var offers = new ArrayList<Recruit>();
        for (var site : position.view.ownCastleCells()) {
            var town = position.town(site);
            if (managed.contains(site)) {
                town.order().ifPresent(order -> book(payroll, site, order));
            } else if (ships.contains(site)) {
                var ship = UnitCatalog.V1.ship();
                chosen.put(site, ship);
                var order = town.order().filter(item -> item.type() == ship).orElseGet(() -> new ProductionOrder(ship));
                book(payroll, site, order);
            } else if (!town.productionBlocked()) {
                offers.addAll(new Reinforcements(position, town, threats, ports.contains(site)).options());
            }
        }
        allocate(offers, payroll, chosen);
        return commands(managed, chosen);
    }

    /**
     * Проверяет, можно ли при пустой казне и нулевом балансе перевести жалование из тыла к фронту.
     * @param busy бойцы, уже использованные в этом ходу
     * @param ports замки для сбора десанта
     * @return сокращение свободного гарнизона ради усиления армии
     */
    public Optional<Command> recover(Set<UnitId> busy, Set<Cell> ports) {
        var towns = position.view.ownCastleCells();
        if (towns.size() < 2 || !position.town(towns.getFirst()).productionBlocked()
                || !position.view.ownOrders().isEmpty() || new Payroll(position.view, 1).after(1) != 0) {
            return Optional.empty();
        }
        var threats = new Threats(position, true);
        var reserve = new RearGuard(position, threats, busy);
        var offers = new ArrayList<Recruit>();
        for (var site : towns) {
            var town = position.town(site);
            offers.addAll(new Reinforcements(position, town, threats, ports.contains(site)).options());
        }
        for (var option : reserve.choices()) {
            var chosen = new HashMap<Cell, UnitType>();
            allocate(offers, new Payroll(option.salary(), HORIZON), chosen);
            chosen.remove(option.site());
            if (chosen.values().stream().anyMatch(type -> type.strength() >= Reinforcements.RESERVE)) {
                return Optional.of(new FieldCommand.Dismiss(option.units()));
            }
        }
        return Optional.empty();
    }

    private void book(Payroll payroll, Cell site, ProductionOrder order) {
        payroll.reserve(Training.of(order, Treasury.bonuses(position.troops(site))), 1);
    }

    private void allocate(List<Recruit> offers, Payroll payroll, Map<Cell, UnitType> chosen) {
        var assigned = assigned();
        offers.sort(Recruit.ORDER);
        for (var offer : offers) {
            if (chosen.containsKey(offer.town()) || staffed(offer, assigned)) {
                continue;
            }
            if (payroll.affords(offer.training(), offer.count())) {
                chosen.put(offer.town(), offer.training().type());
                payroll.reserve(offer.training(), offer.count());
                assigned.merge(offer.target(), offer.count(), Integer::sum);
            }
        }
    }

    private Map<Cell, Integer> assigned() {
        var result = new HashMap<Cell, Integer>();
        for (var entry : position.view.ownOrders()) {
            var order = entry.order();
            result.merge(order.destination(), order.members().size(), Integer::sum);
        }
        return result;
    }

    private boolean staffed(Recruit offer, Map<Cell, Integer> assigned) {
        if (offer.town().equals(offer.target()) || offer.training().spent() > 0) {
            return false;
        }
        int defenders = position.target(offer.target()).units().size();
        int limit = Math.max(UnitStack.FIELD_LIMIT, defenders + 1);
        return assigned.getOrDefault(offer.target(), 0) >= limit;
    }

    private List<Production> commands(Set<Cell> managed, Map<Cell, UnitType> chosen) {
        var result = new ArrayList<Production>();
        for (var site : position.view.ownCastleCells()) {
            var town = position.town(site);
            var desired = Optional.ofNullable(chosen.get(site));
            if (managed.contains(site) || town.productionBlocked()) {
                continue;
            }
            if (!town.order().map(ProductionOrder::type).equals(desired)) {
                result.add(new Production(site, desired, true));
            }
        }
        return List.copyOf(result);
    }
}
