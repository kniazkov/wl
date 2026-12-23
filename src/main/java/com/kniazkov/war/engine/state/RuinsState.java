package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Закрытые данные всех руин одной позиции. Исходные записи общие для всех ветвей расчёта.
 *
 * @param specs защитники и награды, назначенные при создании карты
 * @param taken клетки, в которых защитник уже побеждён
 */
public record RuinsState(Map<Cell, RuinsSpec> specs, Set<Cell> taken) {
    /**
     * Фиксирует исходные записи и отметки о взятии.
     *
     * @throws IllegalArgumentException если для взятых руин нет исходной записи
     * @throws NullPointerException если пропущена коллекция или её элемент
     */
    public RuinsState {
        specs = Map.copyOf(specs);
        taken = Set.copyOf(taken);
        if (!specs.keySet().containsAll(taken)) {
            throw new IllegalArgumentException("Для взятых руин нет исходного описания");
        }
    }

    /**
     * Находит исходную запись для ядра, в том числе после взятия руин.
     *
     * @param cell клетка руин
     * @return неизменяемое описание
     * @throws IllegalArgumentException если на клетке нет руин
     */
    public RuinsSpec at(Cell cell) {
        RuinsSpec spec = specs.get(cell);
        if (spec == null) {
            throw new IllegalArgumentException("Нет описания руин " + cell);
        }
        return spec;
    }

    /**
     * Находит описание для предстоящего поединка или для уже открытого справочника.
     * Право стороны на доступ к справочнику проверяется отдельно.
     *
     * @param cell клетка руин
     * @return описание охраняемых руин или пустой результат после их взятия
     * @throws IllegalArgumentException если на клетке нет руин
     */
    public Optional<RuinsSpec> guarded(Cell cell) {
        RuinsSpec spec = at(cell);
        return taken.contains(cell) ? Optional.empty() : Optional.of(spec);
    }

    RuinsState withTaken(Cell cell) {
        if (guarded(cell).isEmpty()) {
            throw new IllegalStateException("Руины уже взяты " + cell);
        }
        var next = new HashSet<>(taken);
        next.add(cell);
        return new RuinsState(specs, next);
    }

    void validate(WorldMap map, WorldSnapshot snapshot) {
        var sites = map.objects(MapObject.Type.RUINS);
        if (sites.size() != specs.size()) {
            throw new IllegalArgumentException("Число описаний руин не соответствует карте");
        }
        var counts = new EnumMap<Bonus, Integer>(Bonus.class);
        for (MapObject site : sites) {
            RuinsSpec spec = at(site.origin());
            snapshot.validateType(spec.guard());
            if (spec.reward() instanceof BonusReward(Bonus bonus)) {
                int total = counts.merge(bonus, 1, Integer::sum);
                if (total > limit(bonus)) {
                    throw new IllegalArgumentException("Превышен лимит бонуса в руинах " + bonus);
                }
            }
        }
    }

    private static int limit(Bonus bonus) {
        return switch (bonus) {
            case FLIGHT, MOVEMENT -> 1;
            case INVULNERABILITY -> 8;
            default -> Integer.MAX_VALUE;
        };
    }
}
