package com.kniazkov.war.core.unit;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Состояние одного воина в конкретной позиции. Для связи между позициями служит {@link UnitId}.
 *
 * @param id постоянный номер воина в партии
 * @param type общее описание типа войск
 * @param owner сторона воина или {@link Owner#NEUTRAL} для защитника нейтрального замка
 * @param remainingMovement неизрасходованные очки движения
 * @param temples клетки посещённых храмов
 * @param bonuses собственные бонусы рыцаря с учётом повторений
 */
public record Unit(UnitId id, UnitType type, Owner owner, int remainingMovement,
                   Set<Cell> temples, List<Bonus> bonuses) {
    private static final int MAX_STRENGTH = 9;

    /**
     * Создаёт воина с обычным запасом очков движения, без благословений и бонусов.
     *
     * @param id выданный номер
     * @param type тип войск из каталога партии
     * @param owner владелец при появлении воина
     */
    public Unit(UnitId id, UnitType type, Owner owner) {
        this(id, type, owner, type.movement(), Set.of(), List.of());
    }

    /**
     * Проверяет личные характеристики и отделяет данные воина от исходных коллекций.
     *
     * @throws NullPointerException если отсутствует обязательное значение или элемент коллекции
     * @throws IllegalArgumentException если запас очков недопустим или бонусы получил обычный воин
     */
    public Unit {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(owner, "owner");
        temples = Set.copyOf(temples);
        bonuses = List.copyOf(bonuses);
        if (remainingMovement < 0 || remainingMovement > 2 * type.movement()) {
            throw new IllegalArgumentException("Недопустимый остаток очков движения " + remainingMovement);
        }
        if (!bonuses.isEmpty() && !type.canCarryBonuses()) {
            throw new IllegalArgumentException("Только рыцарь может владеть бонусами");
        }
    }

    /** {@return личная сила с благословениями, до поддержки отряда и боевых поправок} */
    public int strength() {
        return Math.min(MAX_STRENGTH, type.strength() + temples.size());
    }

    /** {@return суммарная ценность собственных бонусов} */
    public int bonusValue() {
        return bonuses.stream().mapToInt(Bonus::value).sum();
    }

    /**
     * Запоминает остаток очков после действия или восстановления запаса в начале раунда.
     *
     * @param points новый остаток с учётом возможного удвоения в начале раунда
     * @return состояние того же воина с указанным остатком
     * @throws IllegalArgumentException если остаток отрицателен или превышает удвоенный запас
     */
    public Unit withRemainingMovement(int points) {
        return points == remainingMovement ? this : new Unit(id, type, owner, points, temples, bonuses);
    }

    /**
     * Отмечает посещение храма. Вход в один и тот же храм учитывается один раз.
     *
     * @param temple клетка храма, проверенная ядром
     * @return состояние после посещения
     */
    public Unit withTempleVisited(Cell temple) {
        if (temples.contains(temple)) {
            return this;
        }
        Set<Cell> visited = new HashSet<>(temples);
        visited.add(temple);
        return new Unit(id, type, owner, remainingMovement, visited, bonuses);
    }

    /**
     * Запоминает собственные бонусы после их получения, передачи или расходования.
     *
     * @param items новый список с отдельной записью для каждого экземпляра
     * @return состояние того же воина с указанными бонусами
     * @throws IllegalArgumentException если бонусы назначены обычному воину
     */
    public Unit withBonuses(List<Bonus> items) {
        return bonuses.equals(items) ? this : new Unit(id, type, owner, remainingMovement, temples, items);
    }
}
