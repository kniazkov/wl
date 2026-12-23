package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.rules.movement.MovementProfile;

/**
 * Доступ ядра к замкам одной позиции по любой из четырёх клеток.
 * Операции возвращают новую позицию и сохраняют прежние данные для других ветвей расчёта.
 */
public final class Castles {
    private final WorldState state;
    private final Deployment deployment;

    Castles(WorldState state) {
        this.state = state;
        deployment = state.snapshot().deployment();
    }

    /**
     * Находит состояние замка вместе с его постоянным описанием.
     *
     * @param cell любая клетка замка
     * @return состояние замка в этом снимке
     * @throws IllegalArgumentException если в указанном месте нет замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public CastleState at(Cell cell) {
        return deployment.castle(origin(cell));
    }

    /**
     * Фиксирует подтверждённый заказ после проверки права стороны начать производство.
     *
     * @param side сторона, отдающая приказ
     * @param cell клетка замка
     * @param type тип из списка производства
     * @return позиция после выбора
     * @throws IllegalArgumentException если своего замка нет или тип недоступен
     */
    public WorldState order(Side side, Cell cell, UnitType type) {
        Cell id = origin(cell);
        return update(id, ownedBy(side, id).producing(type));
    }

    /**
     * Снимает заказ с потерей прогресса.
     *
     * @param side владелец замка
     * @param cell клетка замка
     * @return позиция без заказа в указанном замке
     * @throws IllegalArgumentException если в указанном месте нет своего замка
     */
    public WorldState stop(Side side, Cell cell) {
        Cell id = origin(cell);
        return update(id, ownedBy(side, id).stopped());
    }

    /**
     * Записывает улучшение после проверки и списания стоимости исполнителем команды.
     *
     * @param side владелец замка
     * @param cell клетка замка
     * @param round раунд покупки
     * @return позиция с улучшенными укреплениями
     * @throws IllegalArgumentException если в указанном месте нет своего замка
     * @throws IllegalStateException если сейчас улучшение недоступно
     */
    public WorldState recordUpgrade(Side side, Cell cell, int round) {
        Cell id = origin(cell);
        return update(id, ownedBy(side, id).upgraded(round));
    }

    /**
     * Засчитывает завершённый раунд. Для первого шага подготовки считает все бонусы рыцарей гарнизона.
     *
     * @param cell клетка замка
     * @param round номер завершающегося раунда, начиная с единицы
     * @return позиция с новым прогрессом до разрешения выпуска
     * @throws IllegalArgumentException если замка нет или номер раунда некорректен
     * @throws IllegalStateException если предыдущий выпуск не завершён
     */
    public WorldState advance(Cell cell, int round) {
        Cell id = origin(cell);
        CastleState castle = deployment.castle(id);
        boolean beginning = castle.order().filter(order -> order.spentRounds() == 0).isPresent();
        return update(id, castle.advanced(round, beginning ? bonuses(id) : 0));
    }

    /**
     * Фиксирует выпуск на заранее найденной достижимой клетке и начинает новый заказ того же типа.
     * Поиск места по кольцам выполняет вызывающий код.
     *
     * @param cell клетка замка
     * @param destination проверенное место размещения
     * @return номер выпущенного воина и позиция с уже обновлённым заказом
     * @throws IllegalStateException если подготовка не завершена
     * @throws IllegalArgumentException если нет замка или размещение недопустимо
     */
    public UnitIdAllocation release(Cell cell, Cell destination) {
        Cell id = origin(cell);
        CastleState castle = deployment.castle(id);
        CastleState next = castle.afterRelease(true);
        ProductionOrder ready = castle.order().orElseThrow();
        checkDestination(id, ready.type(), destination);
        return update(id, next).troops().add(ready.type(), castle.owner(), destination);
    }

    /**
     * Сбрасывает готовый заказ, для которого исполнитель не нашёл места.
     *
     * @param cell клетка замка
     * @return позиция без нового воина и без заказа в этом замке
     * @throws IllegalArgumentException если замка нет
     * @throws IllegalStateException если нет готового заказа
     */
    public WorldState failRelease(Cell cell) {
        Cell id = origin(cell);
        return update(id, deployment.castle(id).afterRelease(false));
    }

    private void checkDestination(Cell id, UnitType type, Cell destination) {
        if (!type.canJoinGarrison()) {
            if (MovementProfile.SHIP.entryCost(state.map(), destination).isEmpty()) {
                throw new IllegalArgumentException("Кораблю нужна вода");
            }
            return;
        }
        StackSite site = StackSite.at(state.map(), destination);
        boolean room = deployment.at(id).map(stack -> stack.members().size()).orElse(0) < UnitStack.CASTLE_LIMIT;
        if (room) {
            if (!id.equals(site.origin())) {
                throw new IllegalArgumentException("В гарнизоне есть место для нового воина");
            }
            return;
        }
        checkField(type, destination, site);
    }

    private void checkField(UnitType type, Cell cell, StackSite site) {
        MovementProfile profile = type.canFly() ? MovementProfile.FLIGHT : MovementProfile.LAND;
        if (site.castle() || profile.entryCost(state.map(), cell).isEmpty()) {
            throw new IllegalArgumentException("Недоступная клетка выпуска " + cell);
        }
        boolean ruins = state.map().objectAt(cell).filter(object -> object.type() == MapObject.Type.RUINS).isPresent();
        if (ruins && !state.ruinsTaken(cell)) {
            throw new IllegalArgumentException("Нельзя выпустить воина в охраняемых руинах");
        }
    }

    private int bonuses(Cell id) {
        return Math.toIntExact(deployment.at(id).stream()
                .flatMap(stack -> stack.members().stream())
                .flatMap(member -> state.unit(member).orElseThrow().bonuses().stream())
                .filter(bonus -> bonus == Bonus.PRODUCTION)
                .count());
    }

    private CastleState ownedBy(Side side, Cell id) {
        CastleState castle = deployment.castle(id);
        if (castle.owner() != side) {
            throw new IllegalArgumentException("Замок не принадлежит стороне " + side);
        }
        return castle;
    }

    private WorldState update(Cell id, CastleState updated) {
        return state.withTroops(deployment.withCastle(id, updated), state.snapshot().orders());
    }

    private Cell origin(Cell cell) {
        return WorldSnapshot.objectId(state.map(), cell, MapObject.Type.CASTLE);
    }
}
