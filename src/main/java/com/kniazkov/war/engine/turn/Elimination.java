package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Падение последнего замка, решение человека после поражения и завершение партии. */
public final class Elimination {
    private final GameState game;
    private final GameSnapshot snapshot;

    Elimination(GameState game) {
        this.game = game;
        snapshot = game.snapshot();
    }

    /**
     * Завершает захват последнего замка до отступления защитников.
     * Погибшие уже удалены. Спасённые рыцари ещё в гарнизоне, сработавшие бонусы уже израсходованы.
     * Наружу передаётся только итоговая позиция со следующим действием партии.
     * @param victor ходящая сторона, выигравшая штурм или занявшая пустой город
     * @param resolved мир после поединков и расхода очков, до смены владельца
     * @param castle любая клетка захваченного города
     * @param survivors уцелевшие участники атаки, включая корабли
     * @return партия после выбытия защитника
     * @throws IllegalStateException если сейчас нельзя завершать атаку этой стороны
     * @throws IllegalArgumentException если это не последний замок противника или неверно учтены участники
     */
    public GameState capture(Side victor, WorldState resolved, Cell castle, Set<UnitId> survivors) {
        checkAction(victor, resolved);
        Cell origin = resolved.bags().origin(castle);
        var owner = resolved.castles().at(origin).owner();
        if (!(owner instanceof Side defender) || defender == victor || !lastCastle(defender).equals(origin)) {
            throw new IllegalArgumentException("Для выбытия нужен последний замок другой стороны");
        }
        var cleared = removeSavedKnights(resolved, origin);
        var captured = cleared.withCastleOwner(origin, victor).troops().occupy(victor, origin, survivors);
        return afterCapture(victor, captured, List.of());
    }

    private WorldState removeSavedKnights(WorldState resolved, Cell origin) {
        var garrison = resolved.troops().stackAt(origin);
        if (garrison.isEmpty()) {
            return resolved;
        }
        WorldState cleared = resolved;
        for (UnitId id : garrison.orElseThrow().members()) {
            var before = game.world().unit(id).orElseThrow(() -> new IllegalArgumentException("Новый защитник " + id));
            var remaining = resolved.unit(id).orElseThrow().bonuses();
            if (game.world().troops().location(id).filter(origin::equals).isEmpty()
                    || !spentProtection(before.bonuses(), remaining)) {
                throw new IllegalArgumentException("У защитника не учтён расход «Неуязвимости» " + id);
            }
            cleared = cleared.troops().removeCasualty(id, origin);
        }
        return cleared;
    }

    private static boolean spentProtection(List<Bonus> before, List<Bonus> after) {
        if (before.size() != after.size() + 1) {
            return false;
        }
        int index = 0;
        while (index < after.size() && before.get(index) == after.get(index)) {
            index++;
        }
        return before.get(index) == Bonus.INVULNERABILITY
                && before.subList(index + 1, before.size()).equals(after.subList(index, after.size()));
    }

    void checkAction(Side active, WorldState result) {
        game.require(TurnPhase.ORDERS, active);
        if (result.map() != game.world().map() || result.rules() != game.world().rules()) {
            throw new IllegalArgumentException("Для события нужна исходная карта и версия правил");
        }
    }

    private Side defeatedSide(Side victor, WorldState result) {
        var owners = result.snapshot().deployment().castleOwners();
        var previous = snapshot.world().deployment().castleOwners();
        if (!previous.containsAll(owners) || previous.size() != owners.size() + 1) {
            throw new IllegalArgumentException("Один захват может вывести из игры только одну сторону");
        }
        Side lost = previous.stream().filter(side -> !owners.contains(side)).findFirst().orElseThrow();
        Cell castle = lastCastle(lost);
        if (result.castles().at(castle).owner() != victor) {
            throw new IllegalArgumentException("Последний замок должен принадлежать победителю");
        }
        if (game.world().troops().stackAt(castle).stream().flatMap(stack -> stack.members().stream())
                .anyMatch(id -> result.unit(id).isPresent())) {
            throw new IllegalArgumentException("Защитник последнего замка не может отступить");
        }
        return lost;
    }

    GameState afterCapture(Side victor, WorldState result, List<Cell> sites) {
        Side lost = defeatedSide(victor, result);
        var world = result.troops().disband(lost);
        var owners = world.snapshot().deployment().castleOwners();
        if (owners.size() == 1) {
            var phase = snapshot.observing() ? TurnPhase.OBSERVATION_END : TurnPhase.VICTORY;
            return terminal(world, TurnState.forSide(game.turn().round(), phase, victor));
        }
        var dates = new EnumMap<>(snapshot.recruitment());
        dates.remove(lost);
        var pending = game.pickups().afterSites(world, sites).afterEvent(world, lastCastle(lost)).forActive(owners);
        var next = lost == snapshot.human()
                ? TurnState.forSide(game.turn().round(), TurnPhase.OBSERVATION_DECISION, victor) : game.turn();
        return game.transition(world, next, RoundMessages.EMPTY, snapshot.random(), dates, pending);
    }

    private Cell lastCastle(Side side) {
        var castles = snapshot.world().deployment().castlesInCaptureOrder(side);
        if (castles.size() != 1) {
            throw new IllegalArgumentException("У стороны должен быть ровно один замок " + side);
        }
        return castles.getFirst();
    }

    /**
     * Продолжает прерванный ход победителя под управлением ИИ, начиная с ожидающих решений.
     * @return партия в режиме наблюдения
     * @throws IllegalStateException если человек сейчас не выбирает режим наблюдения
     */
    public GameState observe() {
        game.require(TurnPhase.OBSERVATION_DECISION);
        Side victor = game.turn().side().orElseThrow();
        var next = TurnState.forSide(game.turn().round(), TurnPhase.ORDERS, victor);
        return game.transition(game.world(), next, RoundMessages.EMPTY, snapshot.random(), snapshot.recruitment());
    }

    /**
     * Записывает закрытие итога, отказ от наблюдения или подтверждённую остановку наблюдения.
     * @return окончательно закрытая партия
     * @throws IllegalStateException если человек ещё играет или партия уже закрыта
     */
    public GameState finish() {
        var phase = game.turn().phase();
        if (phase != TurnPhase.VICTORY && phase != TurnPhase.OBSERVATION_DECISION && !snapshot.observing()) {
            throw new IllegalStateException("Нет итога или наблюдения для завершения");
        }
        return terminal(game.world(), TurnState.global(game.turn().round(), TurnPhase.CLOSED));
    }

    private GameState terminal(WorldState world, TurnState turn) {
        return game.transition(world, turn, RoundMessages.EMPTY, snapshot.random(), Map.of(), PendingPickups.EMPTY);
    }
}
