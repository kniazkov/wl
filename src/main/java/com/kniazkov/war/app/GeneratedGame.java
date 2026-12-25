package com.kniazkov.war.app;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.generation.balance.BalanceResult;
import com.kniazkov.war.generation.content.ContentResult;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/** Связывает один выбранный вариант генератора с ядром. Ничего не записывает на диск. */
public final class GeneratedGame {
    private GeneratedGame() {
    }

    /**
     * Создаёт начальную позицию победившего варианта без повторного розыгрыша.
     * @param selected расстановка и назначенные цвета
     * @param seed независимое начальное значение случайных событий партии
     * @return позиция до первого сбора налогов
     */
    public static GameState start(BalanceResult.Selected selected, long seed) {
        return start(selected.content(), selected.variant(), selected.colors(), seed);
    }

    /**
     * Собирает позицию до первого сбора налогов. Оценка стартового баланса выполняется отдельно.
     * @param ready наполненная карта
     * @param variant индекс варианта производства от нуля
     * @param colors перестановка включённых цветов в порядке предварительных стартов
     * @param seed начальное значение генераторов самой партии
     * @return партия с гарнизонами, артефактами и охраняемыми руинами
     * @throws IllegalArgumentException если назначены другие участники или цвет назначен дважды
     * @throws IndexOutOfBoundsException если вариант отсутствует
     */
    public static GameState start(ContentResult.Ready ready, int variant, List<Side> colors, long seed) {
        var starts = ready.roads().placement().starts();
        if (colors.size() != starts.size() || !Set.copyOf(colors).equals(Set.copyOf(ready.game().sides()))) {
            throw new IllegalArgumentException("Каждому участнику нужен ровно один старт");
        }
        var map = ready.roads().map();
        var sites = ready.variants().get(variant).castles();
        var castles = new HashMap<Cell, CastleState>();
        for (var site : map.objects(Type.CASTLE)) {
            var origin = site.origin();
            var castle = sites.get(origin);
            int index = starts.indexOf(origin);
            castles.put(origin, index < 0 ? CastleState.neutral(castle.spec(), castle.fortification())
                    : CastleState.starting(castle.spec(), colors.get(index)));
        }
        var world = new WorldState(map, castles, ready.ruins());
        // Номера воинов зависят от координат, а не от порядка обхода хеш-таблицы.
        for (var site : map.objects(Type.CASTLE)) {
            var cell = site.origin();
            for (var type : sites.get(cell).garrison()) {
                world = world.troops().add(type, castles.get(cell).owner(), cell).state();
            }
        }
        return GameState.start(world, ready.game().human(), seed);
    }
}
