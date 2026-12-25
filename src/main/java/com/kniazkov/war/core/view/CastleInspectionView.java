package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.library.CastleEntry;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Сведения о вражеском или нейтральном замке, доступные одной стороне при осмотре.
 * В гарнизоне сохраняем повторения типов. Номера воинов, личные характеристики и заказы скрыты.
 *
 * @param castle верхняя левая клетка замка
 * @param owner текущий владелец, включая нейтрального
 * @param fortification уровень укреплений
 * @param garrison тип каждого защитника в порядке боя, пустой список для замка без гарнизона
 * @param products доступные типы войск в порядке карточек
 * @param knownTax точный налог, если наблюдатель раньше владел замком
 * @param libraryEntry исходная запись о нейтральном замке, если наблюдателю доступен справочник
 */
public record CastleInspectionView(Cell castle, Owner owner, int fortification, List<UnitType> garrison,
                                   List<UnitType> products, OptionalInt knownTax, Optional<CastleEntry> libraryEntry) {
    /**
     * Фиксирует оба списка и проверяет допустимость сведений для текущего владельца.
     * @throws IllegalArgumentException если раскрыт налог нейтрального замка или запись после захвата
     * @throws NullPointerException если отсутствует обязательное поле или тип войск
     */
    public CastleInspectionView {
        Objects.requireNonNull(castle, "castle");
        Objects.requireNonNull(owner, "owner");
        garrison = List.copyOf(garrison);
        products = List.copyOf(products);
        Objects.requireNonNull(knownTax, "knownTax");
        Objects.requireNonNull(libraryEntry, "libraryEntry");
        if (owner == Owner.NEUTRAL && knownTax.isPresent()) {
            throw new IllegalArgumentException("Налог нейтрального замка неизвестен");
        }
        if (owner != Owner.NEUTRAL && libraryEntry.isPresent()) {
            throw new IllegalArgumentException("После захвата замка запись справочника недоступна");
        }
    }

    /** {@return налог для прогноза: известная сумма или 35 для ещё не изученного замка} */
    public int estimatedTax() {
        return knownTax.orElse(35);
    }
}
