package com.kniazkov.war.core.unit;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Неизменяемый каталог типов войск. Все способы доступа возвращают те же экземпляры.
 */
public enum UnitCatalog {
    /** Каталог первой версии правил. */
    V1(List.of(UnitTypeV1.values()));

    private final List<UnitType> ordered;
    private final Map<String, UnitType> types;

    UnitCatalog(List<UnitType> units) {
        ordered = units.stream().sorted(Comparator.comparingInt(UnitType::battleOrder)).toList();
        types = ordered.stream().collect(Collectors.toUnmodifiableMap(UnitType::code, Function.identity()));
        for (int index = 0; index < ordered.size(); index++) {
            if (ordered.get(index).battleOrder() != index + 1) {
                throw new IllegalStateException("Нарушена нумерация типов войск");
            }
        }
    }

    /**
     * Возвращает все типы войск в базовом порядке боя.
     *
     * @return неизменяемый список
     */
    public List<UnitType> all() {
        return ordered;
    }

    /**
     * Находит тип войск по коду из сохранения.
     *
     * @param code постоянный код типа
     * @return общий экземпляр типа для этой версии правил
     * @throws IllegalArgumentException если тип отсутствует в этой версии правил
     */
    public UnitType byCode(String code) {
        UnitType type = types.get(code);
        if (type == null) {
            throw new IllegalArgumentException("Неизвестный тип войск " + code);
        }
        return type;
    }

    /** {@return тип «Копейщик» из этого каталога} */
    public UnitType spearman() {
        return byCode("spearman");
    }

    /** {@return тип «Лучник» из этого каталога} */
    public UnitType archer() {
        return byCode("archer");
    }

    /** {@return тип «Тяжёлый пехотинец» из этого каталога} */
    public UnitType heavyInfantry() {
        return byCode("heavy_infantry");
    }

    /** {@return тип «Орк с топором» из этого каталога} */
    public UnitType orc() {
        return byCode("orc");
    }

    /** {@return тип «Волк» из этого каталога} */
    public UnitType wolf() {
        return byCode("wolf");
    }

    /** {@return тип «Кавалерист» из этого каталога} */
    public UnitType cavalry() {
        return byCode("cavalry");
    }

    /** {@return тип «Пегас» из этого каталога} */
    public UnitType pegasus() {
        return byCode("pegasus");
    }

    /** {@return тип «Грифон» из этого каталога} */
    public UnitType griffin() {
        return byCode("griffin");
    }

    /** {@return тип «Гигант-молотобоец» из этого каталога} */
    public UnitType giant() {
        return byCode("giant");
    }

    /** {@return тип «Минотавр» из этого каталога} */
    public UnitType minotaur() {
        return byCode("minotaur");
    }

    /** {@return тип «Катапульта» из этого каталога} */
    public UnitType catapult() {
        return byCode("catapult");
    }

    /** {@return тип «Слон» из этого каталога} */
    public UnitType elephant() {
        return byCode("elephant");
    }

    /** {@return тип «Волшебник» из этого каталога} */
    public UnitType wizard() {
        return byCode("wizard");
    }

    /** {@return тип «Чёрт» из этого каталога} */
    public UnitType devil() {
        return byCode("devil");
    }

    /** {@return тип «Демон» из этого каталога} */
    public UnitType demon() {
        return byCode("demon");
    }

    /** {@return тип «Дракон» из этого каталога} */
    public UnitType dragon() {
        return byCode("dragon");
    }

    /** {@return тип «Рыцарь» из этого каталога} */
    public UnitType knight() {
        return byCode("knight");
    }

    /** {@return тип «Корабль» из этого каталога} */
    public UnitType ship() {
        return byCode("ship");
    }
}
