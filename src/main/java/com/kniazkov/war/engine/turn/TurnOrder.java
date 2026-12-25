package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.state.WorldSnapshot;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Stream;

/** Очерёдность действующих цветов в текущей позиции. Счёт выбывшей стороны может сохраниться. */
record TurnOrder(WorldSnapshot world, Optional<Side> human) {
    private Stream<Side> active() {
        return Arrays.stream(Side.values()).filter(world.deployment().castleOwners()::contains);
    }

    private Stream<Side> participants(TurnPhase phase) {
        return switch (phase) {
            case PRODUCTION_NOTICE, DESERTION_NOTICE, RECRUITMENT_ARRIVALS, CASTLE_PRODUCTION,
                    RUINS_REWARD ->
                    active().filter(side -> human.filter(side::equals).isPresent());
            case ASSESSMENT -> active().filter(side -> human.filter(side::equals).isEmpty());
            default -> active();
        };
    }

    TurnState first(int round, TurnPhase phase) {
        return TurnState.forSide(round, phase, participants(phase).findFirst().orElseThrow());
    }

    TurnState next(TurnState turn, TurnPhase following) {
        Side current = turn.side().orElseThrow();
        Optional<Side> next = participants(turn.phase()).filter(side -> side.compareTo(current) > 0).findFirst();
        if (next.isPresent()) {
            return TurnState.forSide(turn.round(), turn.phase(), next.orElseThrow());
        }
        return following.bySide() ? first(turn.round(), following) : TurnState.global(turn.round(), following);
    }

    private boolean allows(TurnPhase phase) {
        var owners = world.deployment().castleOwners();
        boolean eliminated = human.filter(owners::contains).isEmpty();
        return switch (phase) {
            case OBSERVATION_DECISION -> human.isPresent() && eliminated && owners.size() > 1;
            case VICTORY -> human.isPresent() && owners.size() == 1;
            case OBSERVATION_END -> eliminated && owners.size() == 1;
            case CLOSED -> owners.size() == 1 || eliminated && !owners.isEmpty();
            default -> owners.size() > 1;
        };
    }

    void validate(TurnState turn) {
        if (!allows(turn.phase()) || !human.map(world.economies()::containsKey).orElse(true)) {
            throw new IllegalArgumentException("Набор участников не соответствует этапу " + turn);
        }
        if (!world.deployment().castleOwners().containsAll(world.units().owners())) {
            throw new IllegalArgumentException("В партии остались воины стороны без замков");
        }
        if (turn.side().isPresent() && participants(turn.phase()).noneMatch(turn.side().orElseThrow()::equals)) {
            throw new IllegalArgumentException("Сторона не участвует в этапе " + turn);
        }
    }
}
