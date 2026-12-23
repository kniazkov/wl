package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.PlannedRelease;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.ReleaseView;
import com.kniazkov.war.core.view.TaxView;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.rules.production.ReleasePlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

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
     * @param cell любая клетка замка
     * @return состояние замка в этом снимке
     * @throws IllegalArgumentException если в указанном месте нет замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public CastleState at(Cell cell) {
        return deployment.castle(origin(cell));
    }

    /**
     * {@return верхняя левая клетка этого замка}
     * @param cell любая из четырёх клеток замка
     */
    public Cell origin(Cell cell) {
        return WorldSnapshot.objectId(state.map(), cell, MapObject.Type.CASTLE);
    }

    /**
     * Находит текущий стартовый замок без обхода владений.
     * @param side сторона партии
     * @return верхняя левая клетка замка или пустой результат, если у стороны нет замков
     */
    public Optional<Cell> startingCastle(Side side) {
        var order = deployment.castlesInCaptureOrder(side);
        return order.isEmpty() ? Optional.empty() : Optional.of(order.getFirst());
    }

    /**
     * Открывает сведения о налогах для осмотра и прогноза одной стороны.
     * Для начисления золота ядро использует налог из постоянного описания каждого своего замка.
     *
     * @param observer сторона, от лица которой выполняется запрос
     * @return сведения этой позиции без перечня прежних владельцев
     * @throws NullPointerException если сторона не задана
     */
    public TaxView taxes(Side observer) {
        Objects.requireNonNull(observer, "observer");
        return cell -> {
            CastleState castle = at(cell);
            return castle.knownTo().contains(observer) ? OptionalInt.of(castle.spec().tax()) : OptionalInt.empty();
        };
    }

    /**
     * Фиксирует подтверждённый заказ, проверяя общую блокировку стороны после дезертирства.
     *
     * @param side сторона, отдающая приказ
     * @param cell клетка замка
     * @param type тип из списка производства
     * @return позиция после выбора
     * @throws IllegalArgumentException если своего замка нет или тип недоступен
     * @throws IllegalStateException если сторона временно не может давать заказы
     */
    public WorldState order(Side side, Cell cell, UnitType type) {
        Cell id = origin(cell);
        CastleState castle = ownedBy(side, id);
        if (state.economy().of(side).productionBlocked()) {
            throw new IllegalStateException("Производство заблокировано для стороны " + side);
        }
        return update(id, castle.producing(type));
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
     * Одним переходом оплачивает подтверждённую покупку и повышает уровень укреплений.
     *
     * @param side владелец замка
     * @param cell клетка замка
     * @param round раунд покупки
     * @return позиция с улучшенными укреплениями
     * @throws IllegalArgumentException если в указанном месте нет своего замка
     * @throws IllegalStateException если сейчас улучшение недоступно или не хватает золота
     */
    public WorldState recordUpgrade(Side side, Cell cell, int round) {
        Cell id = origin(cell);
        CastleState castle = ownedBy(side, id);
        int cost = castle.upgradeCost(round)
                .orElseThrow(() -> new IllegalStateException("Улучшение недоступно в этом раунде"));
        return state.economy().spend(side, cost).castles().update(id, castle.upgraded(round));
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
        return update(id, advanced(id, round));
    }

    /** {@return сведения о занятости и проходимости для независимых прогнозов, без текущих заказов} */
    public ReleaseView releaseView() {
        return new ReleasePosition(state);
    }

    /**
     * Прогнозирует следующий выпуск только для одной стороны с учётом бонусов гарнизонов.
     * Прогноз не резервирует места и не выдаёт номера воинов.
     *
     * @param side сторона, для которой рассчитываем предупреждения
     * @param round номер текущего раунда
     * @return ожидаемые выпуски стороны в порядке обработки, включая возможные срывы
     * @throws IllegalArgumentException если номер раунда некорректен
     */
    public List<PlannedRelease> forecast(Side side, int round) {
        return prepare(List.of(side), round).releases();
    }

    /**
     * Засчитывает завершённый раунд всем замкам и размещает готовых воинов по фактической обстановке.
     * Срыв останавливает только соответствующий заказ. Успех начинает новый заказ того же типа.
     *
     * @param round номер завершающегося раунда
     * @return позиция после выпуска и результаты для сообщений игрокам
     * @throws IllegalArgumentException если номер раунда некорректен
     * @throws IllegalStateException если не завершён выпуск за предыдущий раунд
     */
    public ProductionResult finishProduction(int round) {
        Prepared prepared = prepare(List.of(Side.values()), round);
        WorldState current = prepared.advanced();
        for (PlannedRelease release : prepared.releases()) {
            current = apply(current, release);
        }
        return new ProductionResult(current, prepared.releases());
    }

    private Prepared prepare(List<Side> sides, int round) {
        if (round < 1) {
            throw new IllegalArgumentException("Неверный раунд производства " + round);
        }
        var requests = new ArrayList<ReleaseRequest>();
        Deployment updated = deployment;
        for (Side side : sides) {
            for (Cell id : deployment.castlesOf(side)) {
                CastleState next = advanced(id, round);
                updated = updated.withCastle(id, next);
                next.order().filter(ProductionOrder::ready)
                        .ifPresent(order -> requests.add(new ReleaseRequest(side, id, order.type())));
            }
        }
        WorldState current = state.withTroops(updated, state.snapshot().orders());
        return new Prepared(current, ReleasePlanner.INSTANCE.plan(releaseView(), requests));
    }

    private CastleState advanced(Cell id, int round) {
        CastleState castle = deployment.castle(id);
        boolean beginning = castle.order().filter(order -> order.spentRounds() == 0).isPresent();
        return castle.advanced(round, beginning ? bonuses(id) : 0);
    }

    private static WorldState apply(WorldState current, PlannedRelease release) {
        ReleaseRequest request = release.request();
        Cell id = request.castle();
        Castles castles = current.castles();
        CastleState next = castles.at(id).afterRelease(!release.blocked());
        WorldState updated = castles.update(id, next);
        return release.destination()
                .map(cell -> updated.troops().add(request.type(), request.side(), cell).state())
                .orElse(updated);
    }

    /** Позиция после учёта времени подготовки и ещё не применённый план размещения. */
    private record Prepared(WorldState advanced, List<PlannedRelease> releases) {
    }

    private int bonuses(Cell id) {
        return Math.toIntExact(deployment.at(id).stream()
                .flatMap(stack -> stack.members().stream())
                .flatMap(member -> state.unit(member).orElseThrow().bonuses().stream())
                .filter(bonus -> bonus == Bonus.PRODUCTION)
                .count());
    }

    WorldState capture(Cell cell, Side side) {
        Cell id = origin(cell);
        var previous = deployment.castle(id).owner();
        if (previous == side) {
            return state;
        }
        WorldState captured = state.withSnapshot(state.snapshot().withCastleOwner(id, side));
        if (previous instanceof Side defender) {
            captured = captured.economy().review(defender);
        }
        return captured.economy().review(side);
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
}
