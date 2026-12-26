package com.kniazkov.war.ai.projection;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Индекс состава модели. Таблица идентичностей переживает потерю бойца и разделяется ветвями. */
public final class PresumedRoster {
    private final Map<UnitId, FighterRef> identities;
    private final Map<FighterRef, UnitId> reverse;
    private final Map<Cell, List<PresumedFighter>> stacks;
    private final Map<UnitId, PresumedFighter> living;

    PresumedRoster(Map<UnitId, FighterRef> identities, Map<Cell, List<PresumedFighter>> stacks) {
        this.identities = Map.copyOf(identities);
        var byRef = new HashMap<FighterRef, UnitId>();
        identities.forEach((id, ref) -> {
            if (byRef.put(ref, id) != null) {
                throw new IllegalArgumentException("Повтор ссылки бойца");
            }
        });
        reverse = Map.copyOf(byRef);
        var byCell = new HashMap<Cell, List<PresumedFighter>>();
        var byId = new HashMap<UnitId, PresumedFighter>();
        stacks.forEach((cell, group) -> {
            if (!group.isEmpty()) {
                byCell.put(cell, sorted(group));
            }
            group.forEach(fighter -> index(cell, fighter, byId));
        });
        this.stacks = Map.copyOf(byCell);
        living = Map.copyOf(byId);
    }

    private static List<PresumedFighter> sorted(List<PresumedFighter> group) {
        return group.stream().sorted((first, second) -> StackOrder.INSTANCE.compare(first.model(), second.model()))
                .toList();
    }

    private void index(Cell cell, PresumedFighter fighter, Map<UnitId, PresumedFighter> byId) {
        var id = fighter.model().id();
        if (!cell.equals(fighter.cell()) || !fighter.reference().equals(identities.get(id))
                || byId.put(id, fighter) != null) {
            throw new IllegalArgumentException("Несогласованная идентичность или положение бойца");
        }
    }

    /** {@return все локальные идентичности, включая выбывших участников и приобретённых бойцов} */
    public Map<UnitId, FighterRef> identities() {
        return identities;
    }

    /** {@return стеки в неизменяемом порядке строя} */
    public Map<Cell, List<PresumedFighter>> stacks() {
        return stacks;
    }

    /**
     * Находит исходную открытую ссылку по локальному номеру.
     * @param id номер в этой модели, не в партии
     * @return ссылка, включая выбывшего
     */
    public Optional<FighterRef> reference(UnitId id) {
        return Optional.ofNullable(identities.get(id));
    }

    /**
     * Находит локальный номер по известной ссылке.
     * @param ref исходная ссылка наблюдателя
     * @return локальный номер, включая выбывшего
     */
    public Optional<UnitId> local(FighterRef ref) {
        return Optional.ofNullable(reverse.get(ref));
    }

    /**
     * Находит только существующего бойца.
     * @param id локальный номер
     * @return текущая модель или отсутствие после выбытия
     */
    public Optional<PresumedFighter> fighter(UnitId id) {
        return Optional.ofNullable(living.get(id));
    }

    /**
     * Находит только существующего бойца.
     * @param ref исходная ссылка наблюдателя
     * @return текущая модель или отсутствие после выбытия
     */
    public Optional<PresumedFighter> fighter(FighterRef ref) {
        return local(ref).flatMap(this::fighter);
    }

    /**
     * Возвращает состав указанного места.
     * @param cell каноническая клетка стека
     * @return неизменяемый состав в порядке строя
     */
    public List<PresumedFighter> stack(Cell cell) {
        return stacks.getOrDefault(cell, List.of());
    }

    PresumedRoster advance(ProjectionDelta delta, Side actor) {
        var touched = touched(delta);
        var next = new HashMap<Cell, List<PresumedFighter>>();
        stacks.forEach((cell, group) -> next.put(cell, new ArrayList<>(group.stream()
                .filter(fighter -> !touched.contains(fighter.model().id())).toList())));
        for (var item : delta.placements()) {
            var fighter = living.get(item.unit().id());
            var changed = fighter.placed(item.cell(), item.unit());
            next.computeIfAbsent(item.cell(), ignored -> new ArrayList<>()).add(changed);
        }
        if (delta.recruited().isEmpty()) {
            return new PresumedRoster(identities, next);
        }
        return new RecruitAllocator(identities, next, actor).add(delta.recruited());
    }

    private HashSet<UnitId> touched(ProjectionDelta delta) {
        var ids = new HashSet<>(delta.removed());
        for (var item : delta.placements()) {
            if (!ids.add(item.unit().id())) {
                throw new IllegalArgumentException("Повтор участника условного перехода");
            }
        }
        if (!living.keySet().containsAll(ids)) {
            throw new IllegalArgumentException("Неизвестный или уже выбывший участник перехода");
        }
        return ids;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PresumedRoster roster && identities.equals(roster.identities)
                && stacks.equals(roster.stacks);
    }

    @Override
    public int hashCode() {
        return Objects.hash(identities, stacks);
    }
}
