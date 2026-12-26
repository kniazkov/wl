package com.kniazkov.war.ai.projection;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.rules.combat.BattleOutcome;
import com.kniazkov.war.rules.combat.BattleScenario;
import com.kniazkov.war.rules.combat.BattleTarget;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.rules.movement.RouteBoard;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Неизменяемая предполагаемая позиция P14. Не является состоянием настоящей партии.
 * @param observer исходный наблюдатель
 * @param actor отвечающая сторона
 * @param round номер рассматриваемого раунда
 * @param map неизменяемая география
 * @param castles открытые и условно изменённые города
 * @param roster локальные воины и неизменяемые ссылки исходного наблюдателя
 * @param sites общие значки объектов
 */
public record PresumedPosition(Side observer, Side actor, int round, WorldMap map,
                               Map<Cell, PresumedCastle> castles, PresumedRoster roster, PresumedSites sites) {
    /** Фиксирует структуру и проверяет согласованность модели. */
    public PresumedPosition {
        Objects.requireNonNull(observer, "observer");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(map, "map");
        castles = Map.copyOf(castles);
        Objects.requireNonNull(roster, "roster");
        Objects.requireNonNull(sites, "sites");
        if (observer == actor || round < 1) {
            throw new IllegalArgumentException("Недопустимая перспектива");
        }
        ProjectionValidation.validate(map, castles, roster, sites);
    }

    /**
     * Создаёт условную позицию отвечающего цвета, маскируя скрытое в обоих направлениях.
     * @param graph граф только одного наблюдателя
     * @param actor отвечающий соперник
     * @return начальная публичная модель
     */
    public static PresumedPosition from(PositionGraph graph, Side actor) {
        return PositionCapture.from(graph, actor);
    }

    /**
     * Каноническая клетка стека или объекта.
     * @param cell клетка карты
     * @return верхняя левая клетка объекта или сама клетка
     */
    public Cell site(Cell cell) {
        if (!map.contains(cell)) {
            throw new IllegalArgumentException("Клетка вне карты");
        }
        return map.objectAt(cell).map(MapObject::origin).orElse(cell);
    }

    /**
     * Определяет видимого владельца, включая пустые замки.
     * @param cell клетка карты
     * @return владелец или пустое место
     */
    public Optional<Owner> ownerAt(Cell cell) {
        var origin = site(cell);
        var town = castles.get(origin);
        return town == null ? roster.stack(origin).stream().findFirst().map(fighter -> fighter.model().owner())
                : Optional.of(town.owner());
    }

    /** {@return цвета, у которых в этой ветви остались города} */
    public Set<Side> active() {
        return castles.values().stream().map(PresumedCastle::owner).filter(Side.class::isInstance)
                .map(Side.class::cast).collect(Collectors.toUnmodifiableSet());
    }

    /** {@return неизвестная казна отвечающего цвета, не нулевой баланс} */
    public OptionalLong knownGold() {
        return OptionalLong.empty();
    }

    /** {@return неизвестные действующие заказы движения отвечающего цвета, не факт отмены} */
    public Optional<List<OrderView>> knownOrders() {
        return Optional.empty();
    }

    /** {@return доступ после условного посещения или неизвестная исходная история} */
    public Optional<Boolean> knownLibrary() {
        return sites.readers().contains(actor) ? Optional.of(true) : Optional.empty();
    }

    /**
     * Адаптер маршрутных проходов P03–P07. Неизвестные личные свойства представлены
     * только явно выбранным базовым допущением; частные сведения не заполняются.
     * @return отдельное представление для маршрутных проходов
     */
    public Inspection inspection() {
        return inspection(actor);
    }

    /**
     * Узкая маршрутная перспектива произвольного цвета в той же условной расстановке.
     * Для другого цвета используются полные базовые очки и публичные типы,
     * а не фактические остатки и личные свойства исходного наблюдателя.
     * @param side цвет расчёта
     * @return маршрутное представление этой ветви
     */
    public Inspection inspection(Side side) {
        return new PresumedInspection(this, Objects.requireNonNull(side, "side"));
    }

    /** {@return полная условная расстановка для общих правил маршрута и одного боя P10} */
    public RouteBoard board() {
        return new PresumedRouteBoard(this);
    }

    /**
     * Подготавливает уже выбранный удар к проверке общими правилами P10.
     * @param origin исходный стек
     * @param fighters известные ссылки участников
     * @param target цель
     * @return законный в базовом допущении удар или исключение правил
     */
    public BattleScenario battle(Cell origin, Set<FighterRef> fighters, Cell target) {
        var cell = site(target);
        var owner = ownerAt(cell).orElseThrow();
        var town = castles.get(cell);
        var walls = town == null ? OptionalInt.empty() : OptionalInt.of(town.walls());
        var last = town != null && owner instanceof Side && castles.values().stream()
                .filter(item -> item.owner() == owner).count() == 1;
        var ids = fighters.stream().map(ref -> roster.fighter(ref).orElseThrow().model().id())
                .collect(Collectors.toUnmodifiableSet());
        return new BattleScenario(board(), actor, site(origin), ids, new BattleTarget(cell, owner, walls, last));
    }

    /**
     * Применяет результат уже проверенных условных изменений, не исполняя игровые команды.
     * @param delta условные изменения модели
     * @return новая позиция, исходная остаётся доступной
     */
    public PresumedPosition advance(ProjectionDelta delta) {
        var towns = new HashMap<>(castles);
        delta.castles().forEach((cell, change) -> {
            var town = Optional.ofNullable(towns.get(cell)).orElseThrow();
            towns.put(cell, town.changed(change));
        });
        validateRecruitSources(delta);
        return new PresumedPosition(observer, actor, round, map, towns, roster.advance(delta, actor),
                sites.after(delta));
    }

    private void validateRecruitSources(ProjectionDelta delta) {
        for (var recruit : delta.recruited()) {
            var source = recruit.reference().source();
            if (!map.contains(source) || !site(source).equals(source)) {
                throw new IllegalArgumentException("Неканонический источник условного пополнения");
            }
        }
    }

    /**
     * Записывает уже проверенное небоевое прибытие со всеми клетками пути и автоматическими эффектами.
     * @param placements участники после оплаты движения, в месте назначения
     * @param path посещённые клетки без исходной
     * @return новая позиция с условными посещениями
     */
    public PresumedPosition arrive(List<PlacedFighter> placements, List<Cell> path) {
        return PresumedArrival.apply(this, placements, path);
    }

    PresumedPosition withReaders(Set<Side> readers) {
        return sites.readers().containsAll(readers) ? this
                : new PresumedPosition(observer, actor, round, map, castles, roster, sites.withReaders(readers));
    }

    /**
     * Переносит конкретную ветвь общего боевого расчёта P10 в следующую условную позицию.
     * @param scenario уже выбранный законный удар этой модели
     * @param outcome исход общих правил
     * @return следующая неизменяемая позиция
     */
    public PresumedPosition afterBattle(BattleScenario scenario, BattleOutcome outcome) {
        var next = advance(BattleProjection.delta(this, scenario, outcome));
        if (!next.ownerAt(scenario.target().cell()).equals(outcome.owner())) {
            throw new IllegalArgumentException("Расстановка не соответствует владельцу цели");
        }
        return PresumedArrival.afterBattle(this, next, outcome.survivors());
    }
}
