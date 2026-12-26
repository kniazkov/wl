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
    private final boolean doubled;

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
        doubled = MovementAllowance.doubled(units);
        members = units.stream().map(unit -> {
            boolean passenger = sailing ? unit.type() != types.ship() : carry && unit.type() == types.knight();
            var profile = sailing ? MovementProfile.SHIP : profile(types, unit, flight || passenger);
            return new Traveller(unit, profile, passenger, MovementAllowance.full(unit, doubled));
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

    // Для равномерного состава стоимость шага не зависит от остатка, пока
    // каждый самостоятельно движущийся воин гарантированно способен оплатить его после отдыха.
    Optional<UniformPace> uniformPace() {
        if (!uniform) {
            return Optional.empty();
        }
        var profile = members.getFirst().profile();
        if (members.stream().anyMatch(member -> member.profile() != profile)) {
            return Optional.empty();
        }
        int movers = (int) members.stream().filter(member -> !member.passenger()).count();
        int full = members.stream().filter(member -> !member.passenger()).mapToInt(Traveller::maximum)
                .min().orElse(0);
        return Optional.of(new UniformPace(profile, movers, full));
    }

    record UniformPace(MovementProfile profile, int movers, int full) {
        static final int BLOCKED = -1;
        static final int UNPROVEN = -2;

        int cost(WorldMap map, Cell target) {
            var price = profile.entryCost(map, target);
            if (price.isEmpty()) {
                return BLOCKED;
            }
            int value = price.getAsInt();
            return value <= full ? value * movers : UNPROVEN;
        }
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
        return step(map, target, points, List.of());
    }

    /**
     * Рассчитывает шаг с учётом состава стека на привале. В случае остановки до
     * следующего раунда бонус движения любого остающегося на клетке рыцаря влияет на запас.
     * @param map общая карта
     * @param target место прибытия
     * @param points остатки перед шагом
     * @param atStop воины на текущей клетке, кроме движущейся группы
     * @return результат или пустое значение для невозможного шага
     */
    public Optional<Step> step(WorldMap map, Cell target, List<Integer> points, List<Unit> atStop) {
        if (members.size() == 1) {
            return solo(map, target, points.getFirst(), atStop);
        }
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
        var available = wait ? refill(atStop) : points;
        var rest = new ArrayList<Integer>(members.size());
        for (int i = 0; i < members.size(); i++) {
            int before = available.get(i);
            if (!members.get(i).passenger() && before < costs.get(i)) {
                return Optional.empty();
            }
            rest.add(Math.max(0, before - costs.get(i)));
        }
        return Optional.of(new Step(wait, cost, rest));
    }

    private Optional<Step> solo(WorldMap map, Cell target, int points, List<Unit> atStop) {
        var price = members.getFirst().profile().entryCost(map, target);
        if (price.isEmpty()) {
            return Optional.empty();
        }
        int cost = price.getAsInt();
        boolean wait = points < cost;
        int full = wait ? refill(atStop).getFirst() : points;
        int rest = soloRemaining(points, full, cost);
        return rest < 0 ? Optional.empty() : Optional.of(new Step(wait, cost, List.of(rest)));
    }

    /**
     * Общая оплата обычного шага одного самостоятельно движущегося воина.
     * Если очков не хватает, шаг совершается после восстановления в следующем раунде.
     * @param points фактические очки
     * @param full запас после восстановления на исходной клетке
     * @param cost цена шага согласно профилю
     * @return остаток или минус один, если шаг нельзя оплатить
     */
    public static int soloRemaining(int points, int full, int cost) {
        int available = points >= cost ? points : full;
        return available >= cost ? available - cost : -1;
    }

    /**
     * Восстанавливает очки движущейся группы после остановки в общем стеке.
     * @param atStop остальные воины на клетке
     * @return полный запас каждого участника
     */
    public List<Integer> refill(List<Unit> atStop) {
        boolean faster = doubled || MovementAllowance.doubled(atStop);
        return members.stream().map(member -> MovementAllowance.full(member.unit(), faster)).toList();
    }

    /**
     * Общий остаток независимо движущихся участников; пассажиры не задерживают отряд.
     * @param points остатки в порядке участников
     * @return наименьший запас движущегося самостоятельно
     */
    public int available(List<Integer> points) {
        int result = Integer.MAX_VALUE;
        for (int i = 0; i < members.size(); i++) {
            if (!members.get(i).passenger()) {
                result = Math.min(result, points.get(i));
            }
        }
        return result;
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
