package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Способ передвижения выделенных воинов и расход очков каждого участника. */
public final class TravelParty {
    private final List<Traveller> members;
    private final boolean uniform;

    /**
     * Определяет транспорт по составу именно этого приказа.
     * @param types каталог войск
     * @param units выбранные воины в порядке строя
     */
    public TravelParty(UnitCatalog types, List<Unit> units) {
        boolean sailing = units.stream().anyMatch(unit -> unit.type() == types.ship());
        boolean flight = units.stream().anyMatch(unit -> unit.bonuses().contains(Bonus.FLIGHT));
        boolean carry = !flight && units.size() > 1
                && units.stream().filter(unit -> !unit.type().canFly()).count() == 1;
        boolean doubled = units.stream().anyMatch(unit -> unit.bonuses().contains(Bonus.MOVEMENT));
        members = units.stream().map(unit -> {
            boolean passenger = sailing ? unit.type() != types.ship() : carry && unit.type() == types.knight();
            var profile = sailing ? MovementProfile.SHIP : profile(types, unit, flight || passenger);
            return new Traveller(unit, profile, passenger, unit.type().movement() * (doubled ? 2 : 1));
        }).toList();
        uniform = members.stream().filter(member -> !member.passenger()).map(Traveller::pace).distinct().count() == 1;
    }

    private static MovementProfile profile(UnitCatalog types, Unit unit, boolean flight) {
        return flight ? MovementProfile.FLIGHT : MovementProfile.of(types, unit.type());
    }

    /**
     * Выбирает профиль для предварительной оценки доступности цели.
     * Для смешанного пешего отряда учитываются обычные цены суши.
     * @return общий способ движения без учёта пассажиров
     */
    public MovementProfile profile() {
        var modes = members.stream().filter(member -> !member.passenger())
                .map(Traveller::profile).distinct().toList();
        return modes.size() == 1 ? modes.getFirst() : MovementProfile.LAND;
    }

    /** {@return совпадают ли расходы и запасы у самостоятельно движущихся воинов} */
    public boolean uniform() {
        return uniform;
    }

    /** {@return очки участников перед первым шагом} */
    public List<Integer> initial() {
        return members.stream().map(member -> member.unit().remainingMovement()).toList();
    }

    /**
     * Рассчитывает один шаг с возможным ожиданием следующего раунда.
     * @param map карта
     * @param target место прибытия
     * @param points остатки перед шагом
     * @return расход и остатки или пустой результат при непроходимом рельефе
     */
    public Optional<Step> step(WorldMap map, Cell target, List<Integer> points) {
        boolean wait = false;
        int cost = 0;
        var costs = new ArrayList<Integer>(members.size());
        for (int i = 0; i < members.size(); i++) {
            var member = members.get(i);
            var price = member.profile().entryCost(map, target);
            if (price.isEmpty()) {
                return Optional.empty();
            }
            int value = price.getAsInt();
            costs.add(value);
            if (!member.passenger()) {
                wait |= value > points.get(i);
                cost += value;
            }
        }
        var rest = new ArrayList<Integer>(members.size());
        for (int i = 0; i < members.size(); i++) {
            int before = wait ? members.get(i).maximum() : points.get(i);
            rest.add(Math.max(0, before - costs.get(i)));
        }
        return Optional.of(new Step(wait, cost, rest));
    }

    /**
     * Итог перехода для построения пути и для фактического движения.
     * @param nextRound требуется восстановление очков
     * @param cost суммарная цена для самостоятельно движущихся воинов
     * @param remaining остатки всех участников в порядке исходного списка
     */
    public record Step(boolean nextRound, int cost, List<Integer> remaining) {
        /** Сохраняет неизменяемые остатки. */
        public Step {
            remaining = List.copyOf(remaining);
        }
    }

    private record Pace(MovementProfile profile, int initial, int maximum) {
    }

    private record Traveller(Unit unit, MovementProfile profile, boolean passenger, int maximum) {
        Pace pace() {
            return new Pace(profile, unit.remainingMovement(), maximum);
        }
    }
}
