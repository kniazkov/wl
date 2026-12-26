package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.projection.PresumedCastle;
import com.kniazkov.war.ai.projection.PresumedFighter;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.stream.Collectors;

/** Каноническая запись условия продолжения: только соответствующие условные факты одной позиции. */
final class ContextSignature {
    private ContextSignature() {
    }

    static String of(ActionContext context) {
        var position = context.position();
        var stacks = position.roster().stacks().keySet().stream().sorted(Cell.ROW_ORDER)
                .map(cell -> cell(cell) + "=" + position.roster().stack(cell).stream().map(ContextSignature::fighter)
                        .collect(Collectors.joining(";"))).collect(Collectors.joining("|"));
        var towns = position.castles().keySet().stream().sorted(Cell.ROW_ORDER)
                .map(position.castles()::get).map(ContextSignature::castle).collect(Collectors.joining("|"));
        var reserved = context.reserved().stream().sorted(FighterRef.ORDER).map(ContextSignature::reference)
                .collect(Collectors.joining(";"));
        var recruited = position.roster().identities().values().stream()
                .filter(FighterRef.Recruited.class::isInstance).sorted(FighterRef.ORDER)
                .map(ContextSignature::reference).collect(Collectors.joining(";"));
        // История локальных пополнений нужна даже после гибели: тот же слот
        // нельзя выдать повторно. Номера адаптера не входят в физическое условие.
        return hash(stacks + "#" + towns + "#" + cells(position.sites().bags()) + "#"
                + cells(position.sites().guarded()) + "#" + position.sites().readers().stream().sorted().toList()
                + "#" + context.budget() + "#" + reserved + (recruited.isEmpty() ? "" : "#" + recruited));
    }

    static String plan(ResponsePlan plan) {
        return hash(plan.steps().stream().map(step -> step.kind() + ":" + cell(step.target()) + ":"
                + step.origin().map(ContextSignature::cell).orElse("-") + ":"
                + step.members().stream().sorted(FighterRef.ORDER).map(ContextSignature::reference)
                .collect(Collectors.joining(";")) + ":" + step.detail()).collect(Collectors.joining("|")));
    }

    private static String fighter(PresumedFighter item) {
        var unit = item.model();
        var known = item.knowledge();
        return reference(item.reference()) + ":" + unit.type().code() + ":" + unit.owner() + ":"
                + unit.remainingMovement() + ":" + cells(unit.temples()) + ":" + unit.bonuses() + ":"
                + known.movement() + ":" + known.strength() + ":" + known.bonuses() + ":"
                + known.temples().map(ContextSignature::cells).orElse("?");
    }

    private static String castle(PresumedCastle town) {
        var order = town.order().map(value -> value.map(item -> item.type().code() + ":" + item.spentRounds()
                + ":" + item.remainingRounds()).orElse("-")).orElse("?");
        return cell(town.cell()) + ":" + town.owner() + ":" + town.walls() + ":" + town.tax() + ":" + order;
    }

    private static String reference(FighterRef ref) {
        return ref.canonicalKey();
    }

    private static String cells(Set<Cell> sites) {
        return sites.stream().sorted(Cell.ROW_ORDER).map(ContextSignature::cell).collect(Collectors.joining(";"));
    }

    private static String cell(Cell cell) {
        return cell.x() + "," + cell.y();
    }

    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 отсутствует", ex);
        }
    }
}
