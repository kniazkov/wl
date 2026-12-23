package com.kniazkov.war.engine.state.castle;

import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Состояние замка в одном снимке. Гарнизон находится по клетке в индексе размещения.
 *
 * @param spec постоянные данные этого замка
 * @param owner владелец даже при пустом гарнизоне
 * @param fortification уровень самих укреплений без бонусов защитников
 * @param lastUpgradeRound раунд последней покупки улучшения или ноль
 * @param order единственный заказ, пустое значение означает остановленное производство
 * @param lastProductionRound последний завершённый раунд, уже зачтённый производству, либо ноль
 */
public record CastleState(CastleSpec spec, Owner owner, int fortification, int lastUpgradeRound,
                          Optional<ProductionOrder> order, int lastProductionRound) {
    private static final int MAX_LEVEL = 9;

    /**
     * Проверяет данные позиции, в том числе при восстановлении заказа.
     *
     * @throws IllegalArgumentException если уровень, счётчики или заказ не соответствуют правилам
     * @throws NullPointerException если отсутствуют описание, владелец или признак заказа
     */
    public CastleState {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(order, "order");
        if (fortification < 0 || fortification > MAX_LEVEL || lastUpgradeRound < 0 || lastProductionRound < 0) {
            throw new IllegalArgumentException("Недопустимый уровень укреплений или номер раунда");
        }
        if (owner == Owner.NEUTRAL) {
            checkNeutral(fortification, lastUpgradeRound, order, lastProductionRound);
        }
        order.ifPresent(value -> checkOrder(spec, value, lastProductionRound));
    }

    /**
     * Создаёт стартовый замок стороны с единичными укреплениями без заказа.
     *
     * @param spec данные генератора
     * @param side стартовая сторона
     * @return начальное состояние замка
     * @throws IllegalArgumentException если в стартовом замке задан артефакт
     */
    public static CastleState starting(CastleSpec spec, Side side) {
        if (spec.initialArtifact().isPresent()) {
            throw new IllegalArgumentException("В стартовом замке нет артефакта");
        }
        return new CastleState(spec, side, 1, 0, Optional.empty(), 0);
    }

    /**
     * Создаёт нейтральный замок без заказа.
     *
     * @param spec данные генератора
     * @param level начальный уровень укреплений от одного до пяти
     * @return начальное состояние замка
     * @throws IllegalArgumentException если уровень недопустим
     */
    public static CastleState neutral(CastleSpec spec, int level) {
        return new CastleState(spec, Owner.NEUTRAL, level, 0, Optional.empty(), 0);
    }

    /**
     * Передаёт замок победителю после разрешения боя. Лимит улучшений сохраняется при смене владельца.
     *
     * @param side новый владелец
     * @return состояние после захвата или прежнее при совпадении сторон
     */
    public CastleState capturedBy(Side side) {
        if (owner == side) {
            return this;
        }
        return new CastleState(spec, side, Math.max(0, fortification - 1), lastUpgradeRound,
                Optional.empty(), lastProductionRound);
    }

    /**
     * Учитывает предел уровня и одно улучшение на замок в раунд.
     *
     * @param round текущий раунд, начиная с единицы
     * @return цена следующего уровня или пустой результат, если сейчас улучшать нельзя
     */
    public OptionalInt upgradeCost(int round) {
        if (owner == Owner.NEUTRAL || round <= lastUpgradeRound || fortification == MAX_LEVEL) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(20 * (fortification + 1));
    }

    /**
     * Фиксирует уже оплаченное улучшение.
     *
     * @param round раунд покупки
     * @return состояние с укреплениями на один уровень выше
     * @throws IllegalStateException если улучшение в этом раунде недоступно
     */
    public CastleState upgraded(int round) {
        if (upgradeCost(round).isEmpty()) {
            throw new IllegalStateException("Улучшение укреплений недоступно");
        }
        return new CastleState(spec, owner, fortification + 1, round, order, lastProductionRound);
    }

    /**
     * Выбирает новый тип после подтверждения смены. Повторный выбор сохраняет прогресс.
     *
     * @param type тип войск из постоянного списка замка
     * @return состояние с выбранным заказом
     * @throws IllegalArgumentException если замок нейтрален или тип недоступен
     */
    public CastleState producing(UnitType type) {
        if (order.isPresent() && order.orElseThrow().type() == type) {
            return this;
        }
        return withOrder(new ProductionOrder(type), lastProductionRound);
    }

    /** {@return состояние без заказа и накопленного прогресса} */
    public CastleState stopped() {
        if (order.isEmpty()) {
            return this;
        }
        return new CastleState(spec, owner, fortification, lastUpgradeRound, Optional.empty(), lastProductionRound);
    }

    /**
     * Засчитывает один раунд подготовки. Повторный вызов за тот же раунд сохраняет результат.
     *
     * @param round номер завершённого раунда
     * @param bonuses количество бонусов производства в гарнизоне
     * @return состояние с обновлённым прогрессом
     * @throws IllegalArgumentException если номер раунда некорректен или количество бонусов отрицательно
     * @throws IllegalStateException если предыдущий выпуск ещё не разрешён
     */
    public CastleState advanced(int round, int bonuses) {
        if (round < 1 || round < lastProductionRound) {
            throw new IllegalArgumentException("Неверный раунд производства " + round);
        }
        if (order.isEmpty() || round == lastProductionRound) {
            return this;
        }
        return withOrder(order.orElseThrow().advance(bonuses), round);
    }

    /**
     * Завершает подготовку одного воина после проверки размещения.
     *
     * @param placed удалось ли разместить воина
     * @return новый заказ того же типа при успехе или остановленное производство
     * @throws IllegalStateException если готового заказа нет
     */
    public CastleState afterRelease(boolean placed) {
        ProductionOrder ready = order.filter(ProductionOrder::ready)
                .orElseThrow(() -> new IllegalStateException("Нет готового заказа"));
        return placed ? withOrder(new ProductionOrder(ready.type()), lastProductionRound) : stopped();
    }

    private CastleState withOrder(ProductionOrder next, int round) {
        return new CastleState(spec, owner, fortification, lastUpgradeRound, Optional.of(next), round);
    }

    private static void checkNeutral(int level, int upgrade, Optional<ProductionOrder> order, int production) {
        if (level < 1 || level > 5 || upgrade != 0 || order.isPresent() || production != 0) {
            throw new IllegalArgumentException("Недопустимое состояние нейтрального замка");
        }
    }

    private static void checkOrder(CastleSpec spec, ProductionOrder order, int round) {
        if (!spec.products().contains(order.type()) || order.spentRounds() > round) {
            throw new IllegalArgumentException("Заказ не соответствует возможностям замка или раунду");
        }
    }
}
