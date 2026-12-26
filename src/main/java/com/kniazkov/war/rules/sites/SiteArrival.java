package com.kniazkov.war.rules.sites;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import java.util.List;
import java.util.Optional;

/**
 * Автоматические последствия уже разрешённого входа на клетку, без оплаты движения.
 * @param temple клетка храма, если он находится на месте прибытия
 * @param library есть ли библиотека на месте прибытия
 */
public record SiteArrival(Optional<Cell> temple, boolean library) {
    /** Не требует обращения к игровому сеансу или скрытым сведениям. */
    public SiteArrival {
        if (library && temple.isPresent()) {
            throw new IllegalArgumentException("Два объекта на одной клетке");
        }
    }

    /**
     * Определяет особый объект по общей карте.
     * @param map география партии
     * @param cell место прибытия
     * @return автоматические эффекты входа
     */
    public static SiteArrival at(WorldMap map, Cell cell) {
        var object = map.objectAt(cell);
        return new SiteArrival(object.filter(item -> item.type() == MapObject.Type.TEMPLE).map(MapObject::origin),
                object.filter(item -> item.type() == MapObject.Type.LIBRARY).isPresent());
    }

    /**
     * Благословляет только вошедшего воина, с учётом его прежних посещений и ограничения силы.
     * @param unit вошедший воин
     * @return состояние после обычных автоматических эффектов
     */
    public Unit bless(Unit unit) {
        return temple.map(unit::withTempleVisited).orElse(unit);
    }

    /**
     * Определяет владельца справочника после входа, не раскрывая его содержимое.
     * @param units полный стек на клетке после прибытия
     * @return сторона с рыцарем в библиотеке
     */
    public Optional<Side> reader(List<Unit> units) {
        if (!library) {
            return Optional.empty();
        }
        return units.stream().filter(unit -> unit.type().canCarryBonuses() && unit.owner() instanceof Side)
                .map(unit -> (Side) unit.owner()).findFirst();
    }
}
