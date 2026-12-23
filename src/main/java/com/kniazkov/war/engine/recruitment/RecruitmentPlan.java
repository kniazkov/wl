package com.kniazkov.war.engine.recruitment;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.production.ReleasePlanner;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Закрытая часть предложения, ожидающего решения или закрытия сообщения о прибытии.
 *
 * @param castle замок найма
 * @param offer цена и свита
 * @param destinations проверенные места сначала для рыцаря, затем для спутников в порядке строя
 */
public record RecruitmentPlan(Cell castle, KnightOffer offer, List<Cell> destinations) {
    /**
     * Фиксирует все места группы вместе.
     * @throws IllegalArgumentException если число мест не соответствует составу
     */
    public RecruitmentPlan {
        Objects.requireNonNull(castle, "castle");
        Objects.requireNonNull(offer, "offer");
        destinations = List.copyOf(destinations);
        if (destinations.size() != offer.companions().size() + 1) {
            throw new IllegalArgumentException("Число мест не совпадает с размером группы");
        }
    }

    /**
     * Проверяет свои замки в случайном порядке без повторов и без выдачи номеров воинам.
     * @param world позиция после решений предыдущих сторон
     * @param side нанимающая сторона
     * @param offer неизменные условия для всех попыток
     * @param random генератор найма
     * @return первое подходящее размещение или пустой результат при нехватке мест
     */
    public static Optional<RecruitmentPlan> find(WorldState world, Side side, KnightOffer offer,
                                                 RandomGenerator random) {
        var castles = new ArrayList<>(world.snapshot().deployment().castlesOf(side));
        var view = world.castles().releaseView();
        List<UnitType> group = offer.placementOrder(world.rules().units());
        while (!castles.isEmpty()) {
            if (castles.size() > 1) {
                Collections.swap(castles, random.nextInt(castles.size()), castles.size() - 1);
            }
            Cell candidate = castles.removeLast();
            var places = ReleasePlanner.INSTANCE.planGroup(view, side, candidate, group);
            if (places.isPresent()) {
                return Optional.of(new RecruitmentPlan(candidate, offer, places.orElseThrow()));
            }
        }
        return Optional.empty();
    }

    /**
     * Сверяет загруженное предложение с позицией без розыгрыша, оплаты и выдачи номеров.
     * @param world восстановленная позиция
     * @param side владелец предложения
     * @param paid состоялся ли наём
     * @throws IllegalArgumentException если позиция расходится с сохранённым планом
     */
    public void validate(WorldState world, Side side, boolean paid) {
        if (!world.snapshot().deployment().castlesOf(side).contains(castle)) {
            throw new IllegalArgumentException("Замок найма не принадлежит стороне " + side);
        }
        List<UnitType> types = offer.placementOrder(world.rules().units());
        if (paid) {
            validateArrivals(world, side, types);
            return;
        }
        var places = ReleasePlanner.INSTANCE.planGroup(world.castles().releaseView(), side, castle, types);
        if (world.economy().of(side).gold() < offer.price() || !places.equals(Optional.of(destinations))) {
            throw new IllegalArgumentException("Предложение не соответствует казне или доступным местам");
        }
    }

    private void validateArrivals(WorldState world, Side side, List<UnitType> types) {
        long first = world.snapshot().nextUnitId().value() - types.size();
        for (int index = 0; index < types.size(); index++) {
            UnitId id = new UnitId(first + index);
            var unit = world.unit(id).orElseThrow(() -> new IllegalArgumentException("Нет прибывшего " + id));
            if (unit.type() != types.get(index) || unit.owner() != side
                    || !world.troops().location(id).equals(Optional.of(destinations.get(index)))) {
                throw new IllegalArgumentException("Неверные данные прибывшего " + id);
            }
        }
    }
}
