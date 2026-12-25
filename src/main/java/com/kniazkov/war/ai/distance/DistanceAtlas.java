package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.rules.movement.RouteBoard;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.stream.Collectors;

/**
 * Общие для сторон и ветвей прогноза карты расстояний одной партии.
 * При создании строит граф, затем по запросу готовит поля для выбранных целей и способов движения.
 * Порядок вытеснения влияет только на повторное использование результатов.
 */
public final class DistanceAtlas {
    private final MovementGraph graph;
    private final int capacity;
    private Coasts coasts;
    private final SequencedMap<Key, Slot> fields = new LinkedHashMap<>(16, 0.75f, true);

    /**
     * Готовит связи между клетками и таблицы стоимости входа.
     *
     * @param map неизменяемая география партии
     * @param capacity максимальное число полей в кеше
     * @throws IllegalArgumentException если для кеша не выделено ни одного поля
     */
    public DistanceAtlas(WorldMap map, int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("Кеш должен вмещать хотя бы одно поле");
        }
        this.capacity = capacity;
        graph = new MovementGraph(map);
    }

    /**
     * Готовит или возвращает расстояния до первого кольца вокруг объекта.
     * Все прочие замки считаются открытыми, руины взятыми, клетки свободными.
     * Для предварительного расчёта можно вызвать метод до начала анализа позиции.
     *
     * @param target объект этой карты
     * @param profile единый способ движения на всём пути
     * @return неизменяемое поле, пригодное для чтения даже после вытеснения из кеша
     * @throws IllegalArgumentException если такого объекта на карте нет
     * @throws IndexOutOfBoundsException если начало объекта вне карты
     */
    public DistanceField approaches(MapObject target, MovementProfile profile) {
        return lookup(List.of(graph.targetId(target)), profile);
    }

    /**
     * Готовит за один поиск расстояния и ближайшие цели для всех исходных клеток.
     * Состав набора фиксируется при вызове. Порядок и повторения объектов значения не имеют.
     * Через сами цели путь не проходит. Прочие объекты считаются открытыми.
     *
     * @param targets объекты этой карты, отобранные по сведениям стороны
     * @param profile единый способ движения на всём пути
     * @return неизменяемое поле, для пустого набора на всех клетках результат пуст
     * @throws IllegalArgumentException если какой-либо цели на карте нет
     * @throws IndexOutOfBoundsException если начало какой-либо цели вне карты
     */
    public NearestField nearest(Collection<MapObject> targets, MovementProfile profile) {
        List<Cell> ordered = targets.stream()
                .map(graph::targetId)
                .distinct()
                .sorted(Comparator.comparingInt(graph::vertex))
                .collect(Collectors.toUnmodifiableList());
        return lookup(ordered, profile);
    }

    /**
     * Накладывает на общую географию видимые препятствия одной версии.
     * @param view сведения стороны на этой карте
     * @return поиск целей с учётом занятых клеток
     */
    public TacticalRoutes routes(Inspection view) {
        return new TacticalRoutes(graph, view);
    }

    /** {@return общая для всех сторон связность суши, водоёмов и побережий} */
    public synchronized Coasts coasts() {
        if (coasts == null) {
            coasts = new Coasts(graph);
        }
        return coasts;
    }

    /**
     * Строит подходы к берегам с учётом занятости на момент решения.
     * @param view осмотр владельца
     * @param ship клетка корабля
     * @param passengers число перевозимых воинов, ноль при поиске места посадки
     * @return доступные пути по воде и суше
     */
    public FerryRoutes ferry(Inspection view, Cell ship, int passengers) {
        return new FerryRoutes(graph, view, ship, passengers);
    }

    /**
     * Строит подходы и берега на проекции уже выполненных собственных перемещений.
     * @param board факты карты и фактические стеки рассматриваемого варианта
     * @param side действующая сторона
     * @param ship место корабля на проекции
     * @param passengers число выбранных пассажиров
     * @return предварительные доступные переходы, подлежащие уточнению P03/P04
     */
    public FerryRoutes ferry(RouteBoard board, Side side, Cell ship, int passengers) {
        return new FerryRoutes(graph, board, side, ship, passengers);
    }

    private NearestField lookup(List<Cell> targetIds, MovementProfile profile) {
        Key key = new Key(targetIds, Objects.requireNonNull(profile, "profile"));
        return slot(key).field(graph, key);
    }

    private synchronized Slot slot(Key key) {
        Slot slot = fields.computeIfAbsent(key, ignored -> new Slot());
        if (fields.size() > capacity) {
            fields.pollFirstEntry();
        }
        return slot;
    }

    private record Key(List<Cell> targetIds, MovementProfile profile) {
    }

    /** Запросы одного поля ждут первый расчёт, разные поля можно считать параллельно. */
    private static final class Slot {
        private NearestField value;

        synchronized NearestField field(MovementGraph graph, Key key) {
            if (value == null) {
                value = new ApproachDistances(graph, key.targetIds(), key.profile());
            }
            return value;
        }
    }
}
