package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.roads.RoadResult;
import java.util.List;
import java.util.Map;

/** Наполнение одной попытки. Варианты ещё предстоит сравнить по условиям старта. */
public sealed interface ContentResult {
    /**
     * Общая география и неизменяемые варианты гарнизонов для одной расстановки.
     * @param game настройки и участники без назначения мест
     * @param roads исходная карта с дорожной сетью и предварительными стартами
     * @param ruins содержимое руин по клеткам
     * @param variants допустимые списки в порядке возрастания числа стартов со слонами
     */
    record Ready(NewGame game, RoadResult.Ready roads, Map<Cell, RuinsSpec> ruins,
                 List<Variant> variants) implements ContentResult {
        /** Сохраняет результаты розыгрышей, общие для всех назначений цветов. */
        public Ready {
            ruins = Map.copyOf(ruins);
            variants = List.copyOf(variants);
            if (variants.isEmpty()) {
                throw new IllegalArgumentException("Нужен хотя бы один вариант производства");
            }
        }
    }

    /**
     * Одно распределение производства по всем замкам.
     * @param startingElephants сколько стартовых замков могут готовить слонов
     * @param castles замки по верхним левым клеткам
     */
    record Variant(int startingElephants, Map<Cell, Castle> castles) {
        /** Закрепляет содержимое замков за этим вариантом. */
        public Variant {
            castles = Map.copyOf(castles);
        }
    }

    /**
     * Начальные данные замка до присвоения номеров воинам.
     * @param spec налог, производство и возможный артефакт
     * @param fortification начальный уровень стен
     * @param garrison тип каждого воина, включая повторы и стартового рыцаря
     */
    record Castle(CastleSpec spec, int fortification, List<UnitType> garrison) {
        /** Сохраняет исходный состав гарнизона. */
        public Castle {
            garrison = List.copyOf(garrison);
        }
    }

    /**
     * Отказ до наполнения карты.
     * @param reason результат той же попытки на этапе дорог
     */
    record Rejected(RoadResult.Rejected reason) implements ContentResult {
    }

    /** Причины отказа после прокладки дорог. */
    enum Failure implements ContentResult {
        /** Нет полезной переправы из обязательного островного замка. */
        ISLAND,
        /** Не удалось совместить ограничения на списки производства. */
        PRODUCTION
    }
}
