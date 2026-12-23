package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.state.WorldSnapshot;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Stream;

/** Очерёдность действующих цветов в текущей позиции. Счёт выбывшей стороны может сохраниться. */
record TurnOrder(WorldSnapshot world, Side human) {
    private Stream<Side> active() {
        return Arrays.stream(Side.values()).filter(world.deployment().castleOwners()::contains);
    }

    private Stream<Side> participants(TurnPhase phase) {
        return switch (phase) {
            case PRODUCTION_NOTICE, DESERTION_NOTICE, RECRUITMENT_ARRIVALS -> active().filter(side -> side == human);
            case ASSESSMENT -> active().filter(side -> side != human);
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

    void validate(TurnState turn) {
        if (!world.economies().containsKey(human) || world.deployment().castleOwners().size() < 2) {
            throw new IllegalArgumentException("Неизвестный игрок или меньше двух действующих сторон");
        }
        if (turn.side().isPresent() && participants(turn.phase()).noneMatch(turn.side().orElseThrow()::equals)) {
            throw new IllegalArgumentException("Сторона не участвует в этапе " + turn);
        }
    }
}
