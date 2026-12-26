package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.strength.FighterRef;
import java.util.List;
import java.util.stream.IntStream;

/** Нейтральный гарнизон не получает подкреплений и не делает ходов. */
final class NeutralDefense {
    private NeutralDefense() {
    }

    static DefenseVariant variant(DefenseQuery query) {
        return new DefenseVariant(List.of(), query.attacks().stream().map(deadline -> garrison(query, deadline))
                .toList());
    }

    private static Garrison garrison(DefenseQuery query, AttackDeadline deadline) {
        var types = query.graph().facts().castle(deadline.castle()).orElseThrow().garrison();
        return new Garrison(deadline, IntStream.range(0, types.size()).mapToObj(slot -> {
            var type = types.get(slot);
            return new Defender(new FighterRef.Visible(deadline.castle(), slot, type), type, type.strength());
        }).toList());
    }
}
