package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bag;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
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
     * Находит мешок для ядра независимо от прав наблюдателя.
     *
     * @param cell клетка поля или любая из четырёх клеток замка
     * @return мешок или пустой результат, если вещей здесь нет
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public Optional<Bag> at(Cell cell) {
        Cell origin = StackSite.at(state.map(), cell).origin();
        return Optional.ofNullable(snapshot.bags().get(origin));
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
        Cell origin = StackSite.at(state.map(), cell).origin();
        if (guarded(origin) || snapshot.knightSideAt(origin).filter(owner -> owner == side).isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(snapshot.bags().get(origin));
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
        if (!BagPlacement.supported(state.map(), cell) || guarded(cell)) {
            throw new IllegalArgumentException("Передача бонусов недоступна на клетке " + cell);
        }
        return cell;
    }

    private boolean guarded(Cell cell) {
        return snapshot.ruins().specs().containsKey(cell) && !snapshot.takenRuins().contains(cell);
    }

    private WorldState apply(UnitId id, Cell cell, List<Bonus> carried, List<Bonus> contents) {
        WorldSnapshot updated = snapshot.updateAndReorder(id, unit -> unit.withBonuses(carried));
        return state.withSnapshot(updated.withBags(BagPlacement.replace(snapshot.bags(), cell, contents)));
    }
}
