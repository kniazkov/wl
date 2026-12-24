package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bag;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.rules.bonus.BonusTransfer;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Мешки одной позиции. После боя исполнитель разрешает подбор только по завершении всего сражения.
 * При переносе меняются вещи рыцаря, его место в строю и мешок в одной новой позиции.
 */
public final class Bags {
    private final WorldState state;
    private final WorldSnapshot snapshot;

    Bags(WorldState state) {
        this.state = state;
        snapshot = state.snapshot();
    }

    /**
     * Определяет общий ключ мешка и предложения подбора.
     * @param cell клетка поля или любая клетка замка
     * @return сама клетка поля или верхняя левая клетка замка
     */
    public Cell origin(Cell cell) {
        return StackSite.at(state.map(), cell).origin();
    }

    /**
     * Находит мешок для ядра независимо от прав наблюдателя.
     *
     * @param cell клетка поля или любая из четырёх клеток замка
     * @return мешок или пустой результат, если вещей здесь нет
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public Optional<Bag> at(Cell cell) {
        return Optional.ofNullable(snapshot.bags().get(origin(cell)));
    }

    /**
     * Проверяет наличие мешка и право увидеть его содержимое за одно обращение к списку мешков.
     * В охраняемых руинах даже читатель справочника видит только значок существующего мешка.
     * @param side сторона наблюдателя
     * @param cell клетка поля или любая клетка замка
     * @return доступные наблюдателю сведения
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public BagInspectionView inspect(Side side, Cell cell) {
        Cell site = origin(cell);
        Bag bag = snapshot.bags().get(site);
        if (bag == null) {
            return BagInspectionView.ABSENT;
        }
        if (guarded(site) || snapshot.knightSideAt(site).filter(owner -> owner == side).isEmpty()) {
            return BagInspectionView.HIDDEN;
        }
        return new BagInspectionView.Opened(bag);
    }

    /**
     * Открывает содержимое мешка стороне, чей рыцарь стоит на месте или в гарнизоне.
     * В охраняемых руинах содержимое скрыто от всех.
     *
     * @param side сторона наблюдателя
     * @param cell клетка поля или замка
     * @return доступный мешок или пустой результат
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public Optional<Bag> visibleTo(Side side, Cell cell) {
        return inspect(side, cell) instanceof BagInspectionView.Opened(var bag)
                ? Optional.of(bag) : Optional.empty();
    }

    /**
     * Собирает текущее содержимое уже открытого окна, включая весь гарнизон после перестроения.
     * Перед первым показом наличие мешка проверяется через {@link #visibleTo(Side, Cell)}.
     * @param side владелец рыцарей
     * @param cell место подбора
     * @return рыцари и доступные им вещи
     * @throws IllegalArgumentException если продолжать подбор в этом месте нельзя
     */
    public PickupView pickupView(Side side, Cell cell) {
        Cell site = origin(cell);
        if (!accessible(site)) {
            throw new IllegalArgumentException("Подбор недоступен на клетке " + site);
        }
        var knights = state.troops().stackAt(site).stream()
                .filter(stack -> stack.owner() == side)
                .flatMap(stack -> stack.members().stream())
                .map(id -> state.unit(id).orElseThrow())
                .filter(unit -> unit.type() == state.rules().units().knight())
                .toList();
        return new PickupView(site, knights, BagPlacement.contents(snapshot.bags(), site));
    }

    /**
     * Перекладывает выбранные вещи рыцаря в местный мешок, создавая его при необходимости.
     *
     * @param side сторона, отдающая приказ
     * @param id номер своего рыцаря
     * @param indices номера строк среди вещей рыцаря в этой позиции, начиная с нуля
     * @return позиция после сброса без расхода очков движения
     * @throws IllegalArgumentException если недопустимы рыцарь, место или выбор вещей
     */
    public WorldState drop(Side side, UnitId id, Set<Integer> indices) {
        Unit knight = knight(side, id);
        Cell cell = site(id);
        var move = BonusTransfer.move(knight.bonuses(), BagPlacement.contents(snapshot.bags(), cell), indices);
        return apply(id, cell, move.remaining(), move.combined());
    }

    /**
     * Перекладывает выбранные вещи из местного мешка рыцарю. Пустой мешок исчезает.
     *
     * @param side сторона, отдающая приказ
     * @param id номер своего рыцаря
     * @param indices номера строк в мешке в этой позиции, начиная с нуля
     * @return позиция после подбора без расхода очков движения
     * @throws IllegalArgumentException если недопустимы рыцарь, место или выбор вещей
     */
    public WorldState pickUp(Side side, UnitId id, Set<Integer> indices) {
        Unit knight = knight(side, id);
        Cell cell = site(id);
        var move = BonusTransfer.move(BagPlacement.contents(snapshot.bags(), cell), knight.bonuses(), indices);
        return apply(id, cell, move.combined(), move.remaining());
    }

    private Unit knight(Side side, UnitId id) {
        return state.unit(id)
                .filter(unit -> unit.owner() == side && unit.type() == state.rules().units().knight())
                .orElseThrow(() -> new IllegalArgumentException("Нужен свой рыцарь " + id));
    }

    private Cell site(UnitId id) {
        Cell cell = snapshot.deployment().requireLocation(id);
        if (!accessible(cell)) {
            throw new IllegalArgumentException("Передача бонусов недоступна на клетке " + cell);
        }
        return cell;
    }

    /**
     * Проверяет место передачи независимо от наличия вещей в мешке.
     * @param cell клетка рыцаря
     * @return доступна ли передача здесь
     */
    public boolean accessible(Cell cell) {
        return state.map().hasGround(cell) && !guarded(cell);
    }

    private boolean guarded(Cell cell) {
        return snapshot.ruins().specs().containsKey(cell) && !snapshot.takenRuins().contains(cell);
    }

    private WorldState apply(UnitId id, Cell cell, List<Bonus> carried, List<Bonus> contents) {
        WorldSnapshot updated = snapshot.updateAndReorder(id, unit -> unit.withBonuses(carried));
        return state.withSnapshot(updated.withBags(BagPlacement.replace(snapshot.bags(), cell, contents)));
    }
}
